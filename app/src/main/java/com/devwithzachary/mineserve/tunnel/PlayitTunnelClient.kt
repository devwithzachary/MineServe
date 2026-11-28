package com.devwithzachary.mineserve.tunnel

import android.content.Context
import android.os.Build
import android.util.Log
import com.devwithzachary.mineserve.engine.PRootConfig
import com.devwithzachary.mineserve.engine.PRootEngine
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.api.MineServeHttpClient
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayitTunnelClient(
    private val context: Context,
    private val localPort: Int = 25565,
    private val secret: String = "",
    private val onStateChanged: (TunnelState) -> Unit
) {
    companion object {
        private const val TAG = "PlayitTunnelClient"
        private const val PLAYIT_VERSION = "v0.15.26"
        private val ANSI_REGEX = Regex("\u001B\\[[0-9;]*[a-zA-Z]")
        private val CLAIM_URL_REGEX = Regex("https://playit\\.gg/claim/[a-zA-Z0-9_-]+")

        // Matches: "abc.ply.gg:12345 => 127.0.0.1:25565" or "cool.joinmc.link => 127.0.0.1:25565" or "147.185.221.16:12345 => 127.0.0.1:25565"
        private val MAPPING_ARROW_REGEX = Regex("""([a-zA-Z0-9_.-]+(?::[0-9]+)?)\s*=>\s*(?:127\.0\.0\.1|localhost|0\.0\.0\.0|\[::1\]|local)""", RegexOption.IGNORE_CASE)

        // Matches playit / joinmc domains: "abc.ply.gg:12345" or "xyz.gl.joinmc.link" or "myname.playit.gg:25565"
        private val DOMAIN_ADDR_REGEX = Regex("""\b([a-zA-Z0-9_.-]+\.(?:ply\.gg|joinmc\.link|playit\.gg))(?::([0-9]+))?\b""", RegexOption.IGNORE_CASE)

        // Matches IP:port before arrow: "147.185.221.16:12345 =>"
        private val IP_PORT_ARROW_REGEX = Regex("""\b((?:\d{1,3}\.){3}\d{1,3}):([0-9]+)\s*=>""")

        private fun stripAnsi(text: String): String {
            return ANSI_REGEX.replace(text, "")
        }
    }

    private var tunnelJob: Job? = null
    private var process: Process? = null
    private val isExplicitlyStopped = AtomicBoolean(false)

    fun start(scope: CoroutineScope) {
        stop()
        isExplicitlyStopped.set(false)
        tunnelJob = scope.launch(Dispatchers.IO) {
            runPlayitLoop(scope)
        }
    }

    private fun destroyProcessSafely(proc: Process?) {
        if (proc == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                proc.destroyForcibly()
            } else {
                proc.destroy()
            }
        } catch (_: Exception) { /* Ignore process destroy error */ }
    }

    fun stop() {
        isExplicitlyStopped.set(true)
        tunnelJob?.cancel()
        tunnelJob = null
        destroyProcessSafely(process)
        process = null
        onStateChanged(TunnelState.Disconnected)
    }

    private suspend fun runPlayitLoop(parentScope: CoroutineScope) {
        val effectiveLocalPort = if (localPort in 1..65535) localPort else 25565
        val nativeLibDir = File(context.applicationInfo.nativeLibraryDir)
        val bundledPlayit = File(nativeLibDir, "libplayit.so")
        val isNativeExecutableAvailable = bundledPlayit.exists() && bundledPlayit.canExecute()

        val pRootEngine = if (!isNativeExecutableAvailable) PRootEngine(context) else null
        val rootfsUsrLocalBin = if (!isNativeExecutableAvailable) File(pRootEngine!!.rootfsDir, "usr/local/bin").apply { mkdirs() } else null
        val rootfsPlayitBin = if (!isNativeExecutableAvailable) File(rootfsUsrLocalBin!!, "playit") else null

        val configDir = File(context.filesDir, ".config/playit_gg").apply { mkdirs() }
        val configFile = File(configDir, "playit.toml")

        // Auto-migrate secret config from old rootfs if native config does not exist
        if (!configFile.exists() || configFile.length() == 0L) {
            val candidateOldConfigs = listOf(
                File(context.filesDir, "ubuntu_rootfs/root/.config/playit_gg/playit.toml"),
                File(context.filesDir, "ubuntu_rootfs/root/.config/playit/playit.toml"),
                File(context.filesDir, "ubuntu_rootfs/root/playit.toml"),
                File(context.filesDir, "ubuntu_rootfs/etc/playit/playit.toml")
            )
            for (candidate in candidateOldConfigs) {
                if (candidate.exists() && candidate.isFile && candidate.length() > 0L) {
                    try {
                        candidate.copyTo(configFile, overwrite = true)
                        Log.i(TAG, "Migrated Playit configuration from ${candidate.absolutePath} to ${configFile.absolutePath}")
                        break
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not migrate Playit config from rootfs: ${e.message}")
                    }
                }
            }
        }

        while (parentScope.isActive && !isExplicitlyStopped.get()) {
            try {
                if (isExplicitlyStopped.get()) break
                onStateChanged(TunnelState.Connecting("Initializing Playit.gg agent..."))

                val pb: ProcessBuilder
                if (isNativeExecutableAvailable) {
                    // Prepare native process command from nativeLibraryDir outside PRoot
                    val cmd = mutableListOf(bundledPlayit.absolutePath, "--stdout")
                    if (secret.isNotBlank()) {
                        cmd.add("--secret")
                        cmd.add(secret.trim())
                    } else {
                        cmd.add("--secret_path")
                        cmd.add(configFile.absolutePath)
                    }
                    cmd.add("start")

                    Log.i(TAG, "Starting native Playit process: ${cmd.joinToString(" ")}")
                    onStateChanged(TunnelState.Connecting("Connecting to Playit.gg network..."))

                    pb = ProcessBuilder(cmd)
                    pb.directory(context.filesDir)
                    pb.environment()["HOME"] = context.filesDir.absolutePath
                    pb.environment()["TMPDIR"] = context.cacheDir.absolutePath
                    if (secret.isNotBlank()) {
                        pb.environment()["PLAYIT_SECRET"] = secret.trim()
                    }
                } else {
                    // Fallback to PRoot when bundled native library is not available
                    val playitBin = rootfsPlayitBin!!
                    if (!playitBin.exists() || playitBin.length() == 0L || !playitBin.canExecute()) {
                        onStateChanged(TunnelState.Connecting("Downloading Playit.gg agent..."))
                        downloadBinary(playitBin)
                    }
                    playitBin.setExecutable(true, false)

                    val innerCmd = mutableListOf("/usr/local/bin/playit", "--stdout")
                    if (secret.isNotBlank()) {
                        innerCmd.add("--secret")
                        innerCmd.add(secret.trim())
                    }
                    innerCmd.add("start")

                    val prootCmd = pRootEngine!!.buildPRootCommand(
                        command = innerCmd,
                        config = PRootConfig(
                            rootfsDir = pRootEngine.rootfsDir,
                            tmpDir = pRootEngine.tmpDir,
                            workingDir = "/root"
                        ),
                        loginUser = "root"
                    )

                    Log.i(TAG, "Starting fallback PRoot Playit process: ${prootCmd.joinToString(" ")}")
                    onStateChanged(TunnelState.Connecting("Connecting to Playit.gg network..."))

                    pb = ProcessBuilder(prootCmd)
                    pb.directory(pRootEngine.tmpDir)
                    val envMap = pRootEngine.getEnvironmentVariables("root")
                    for ((k, v) in envMap) {
                        pb.environment()[k] = v
                    }
                    if (secret.isNotBlank()) {
                        pb.environment()["PLAYIT_SECRET"] = secret.trim()
                    }
                }

                pb.redirectErrorStream(true)

                val proc = pb.start()
                process = proc

                val reader = BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8))
                var assignedAddress: String? = null
                var hasClaimed = false

                // Parallel coroutine to query Playit REST API using the secret key
                val apiPollJob = parentScope.launch(Dispatchers.IO) {
                    while (isActive && !isExplicitlyStopped.get()) {
                        val currentSecret = findSecretKey()
                        if (currentSecret != null) {
                            val runData = fetchPlayitTunnels(currentSecret)
                            if (runData != null) {
                                hasClaimed = true
                                if (runData.tunnels.isNotEmpty()) {
                                    val matchingTunnel = runData.tunnels.firstOrNull { it.localPort == effectiveLocalPort }
                                        ?: runData.tunnels.first()

                                    val host = matchingTunnel.customDomain?.ifBlank { null }
                                        ?: matchingTunnel.assignedDomain
                                    val port = matchingTunnel.portFrom
                                    val full = if (port == 25565 && host.endsWith("joinmc.link")) host else "$host:$port"

                                    if (assignedAddress != full) {
                                        assignedAddress = full
                                        Log.i(TAG, "Playit tunnel active from REST API: $full")
                                        onStateChanged(
                                            TunnelState.Connected(
                                                publicHost = host,
                                                publicPort = port,
                                                fullAddress = full,
                                                provider = TunnelProvider.PLAYIT
                                            )
                                        )
                                    }
                                } else {
                                    if (assignedAddress == null) {
                                        onStateChanged(
                                            TunnelState.Connecting(
                                                message = "Playit online: No tunnel created on playit.gg",
                                                claimUrl = null
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        delay(2500L)
                    }
                }

                while (parentScope.isActive && !isExplicitlyStopped.get()) {
                    val rawLine = reader.readLine() ?: break
                    val line = stripAnsi(rawLine).trim()
                    Log.d(TAG, "[playit] $line")

                    // Check for Claim URL
                    val claimMatch = CLAIM_URL_REGEX.find(line)
                    if (claimMatch != null && !hasClaimed && assignedAddress == null) {
                        val claimUrl = claimMatch.value
                        onStateChanged(
                            TunnelState.Connecting(
                                message = "Playit setup: Claim tunnel to connect",
                                claimUrl = claimUrl
                            )
                        )
                        continue
                    }

                    // Check for Claim Authorization / Setup Complete indicators
                    if (!hasClaimed && (
                        line.contains("Loaded secret", ignoreCase = true) ||
                        line.contains("Registered agent", ignoreCase = true) ||
                        line.contains("Agent registered", ignoreCase = true) ||
                        line.contains("Authenticated with playit", ignoreCase = true) ||
                        line.contains("starting up tunnel connection", ignoreCase = true) ||
                        line.contains("tunnel running", ignoreCase = true) ||
                        line.contains("TUNNELS", ignoreCase = true) ||
                        line.contains("setup, secret written", ignoreCase = true)
                    )) {
                        hasClaimed = true
                        if (assignedAddress == null) {
                            onStateChanged(
                                TunnelState.Connecting(
                                    message = "Playit agent claimed! Loading tunnels...",
                                    claimUrl = null
                                )
                            )
                        }
                    }

                    // Check for Mapping Arrow (e.g. "abc.ply.gg:12345 => 127.0.0.1:25565")
                    val arrowMatch = MAPPING_ARROW_REGEX.find(line)
                    if (arrowMatch != null) {
                        val fullHostPort = arrowMatch.groupValues[1]
                        val host = if (fullHostPort.contains(':')) fullHostPort.substringBefore(':') else fullHostPort
                        val port = if (fullHostPort.contains(':')) {
                            fullHostPort.substringAfter(':').toIntOrNull() ?: 25565
                        } else 25565

                        assignedAddress = "$host:$port"
                        hasClaimed = true
                        Log.i(TAG, "Playit public tunnel connected via arrow mapping: $assignedAddress")
                        onStateChanged(
                            TunnelState.Connected(
                                publicHost = host,
                                publicPort = port,
                                fullAddress = assignedAddress,
                                provider = TunnelProvider.PLAYIT
                            )
                        )
                        continue
                    }

                    // Check for Domain Match (e.g. "subdomain.ply.gg:12345" or "foo.joinmc.link")
                    val domainMatch = DOMAIN_ADDR_REGEX.find(line)
                    if (domainMatch != null && assignedAddress == null) {
                        val host = domainMatch.groupValues[1]
                        val portStr = domainMatch.groupValues.getOrNull(2)
                        val port = if (!portStr.isNullOrBlank()) portStr.toIntOrNull() ?: 25565 else 25565
                        assignedAddress = "$host:$port"
                        hasClaimed = true
                        Log.i(TAG, "Playit public tunnel connected via domain match: $assignedAddress")
                        onStateChanged(
                            TunnelState.Connected(
                                publicHost = host,
                                publicPort = port,
                                fullAddress = assignedAddress,
                                provider = TunnelProvider.PLAYIT
                            )
                        )
                        continue
                    }

                    // Check for IP:Port before arrow match
                    val ipMatch = IP_PORT_ARROW_REGEX.find(line)
                    if (ipMatch != null && assignedAddress == null) {
                        val host = ipMatch.groupValues[1]
                        val port = ipMatch.groupValues[2].toIntOrNull() ?: 25565
                        assignedAddress = "$host:$port"
                        hasClaimed = true
                        Log.i(TAG, "Playit public tunnel connected via IP mapping: $assignedAddress")
                        onStateChanged(
                            TunnelState.Connected(
                                publicHost = host,
                                publicPort = port,
                                fullAddress = assignedAddress,
                                provider = TunnelProvider.PLAYIT
                            )
                        )
                        continue
                    }

                    // Check for No Tunnels notice if claimed but 0 tunnels
                    if (hasClaimed && assignedAddress == null && (
                        line.contains("0 tunnels", ignoreCase = true) ||
                        line.contains("No tunnels configured", ignoreCase = true)
                    )) {
                        onStateChanged(
                            TunnelState.Connecting(
                                message = "Playit online: No tunnel created on playit.gg",
                                claimUrl = null
                            )
                        )
                    }

                    // Check for general errors
                    if (line.contains("error", ignoreCase = true) &&
                        !line.contains("loading secret", ignoreCase = true) &&
                        !line.contains("no secret", ignoreCase = true) &&
                        !line.contains("TooManyRequests", ignoreCase = true) &&
                        assignedAddress == null
                    ) {
                        Log.w(TAG, "Playit error in output: $line")
                    }
                }

                apiPollJob.cancel()

                val exitCode = proc.waitFor()
                Log.i(TAG, "Playit process exited with code $exitCode")

                if (isExplicitlyStopped.get()) break
                if (exitCode != 0) {
                    throw Exception("Playit agent exited with code $exitCode")
                }

            } catch (e: CancellationException) {
                Log.d(TAG, "Playit tunnel cancelled gracefully")
                break
            } catch (e: Exception) {
                if (isExplicitlyStopped.get() || !parentScope.isActive) {
                    Log.d(TAG, "Playit tunnel stopped intentionally")
                    break
                }
                Log.e(TAG, "Playit tunnel error: ${e.message}", e)
                onStateChanged(TunnelState.Error(e.message ?: "Playit connection failed"))
            } finally {
                destroyProcessSafely(process)
                process = null
            }

            if (!parentScope.isActive || isExplicitlyStopped.get()) break
            delay(5000L)
        }

        if (isExplicitlyStopped.get()) {
            onStateChanged(TunnelState.Disconnected)
        }
    }

    private suspend fun downloadBinary(targetFile: File) = withContext(Dispatchers.IO) {
        val arch = when (Build.SUPPORTED_ABIS.firstOrNull() ?: "") {
            "arm64-v8a" -> "aarch64"
            "x86_64" -> "x86_64"
            "armeabi-v7a", "armeabi" -> "armv7"
            else -> "aarch64"
        }
        val downloadUrl = "https://github.com/playit-cloud/playit-agent/releases/download/$PLAYIT_VERSION/playit-linux-$arch"
        Log.i(TAG, "Downloading Playit binary from $downloadUrl to ${targetFile.absolutePath}")

        val request = MineServeHttpClient.newGetRequest(downloadUrl)

        val tempFile = File(targetFile.parentFile, "playit.tmp")
        MineServeHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to download Playit binary: HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response downloading Playit")
            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
        }

        if (tempFile.exists() && tempFile.length() > 0L) {
            targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            targetFile.setExecutable(true, false)
            Log.i(TAG, "Playit binary downloaded successfully (${targetFile.length()} bytes)")
        } else {
            throw Exception("Failed to download Playit agent binary")
        }
    }

    private fun findSecretKey(): String? {
        if (secret.isNotBlank()) return secret.trim()

        val paths = listOf(
            File(context.filesDir, ".config/playit_gg/playit.toml"),
            File(context.filesDir, "playit.toml"),
            File(context.filesDir, "../.config/playit_gg/playit.toml"),
            File(context.filesDir, "ubuntu_rootfs/root/.config/playit_gg/playit.toml"),
            File(context.filesDir, "ubuntu_rootfs/root/.config/playit/playit.toml"),
            File(context.filesDir, "ubuntu_rootfs/root/playit.toml"),
            File(context.filesDir, "ubuntu_rootfs/etc/playit/playit.toml")
        )

        for (file in paths) {
            if (file.exists() && file.isFile) {
                try {
                    val content = file.readText()
                    val regex = Regex("""secret(?:_key)?\s*=\s*["']([^"']+)["']""")
                    val match = regex.find(content)
                    if (match != null) {
                        return match.groupValues[1].trim()
                    }
                } catch (e: Exception) { Log.w(TAG, "Failed to parse Playit output", e) }
            }
        }
        return null
    }

    private suspend fun fetchPlayitTunnels(secretKey: String): PlayitRunData? = withContext(Dispatchers.IO) {
        try {
            val request = MineServeHttpClient.newRequestBuilder("https://api.playit.gg/agents/rundata")
                .post("{}".toRequestBody("application/json".toMediaType()))
                .header("Authorization", "Agent-Key $secretKey")
                .build()

            MineServeHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val responseText = response.body?.string() ?: return@withContext null
                    return@withContext parsePlayitRunData(responseText)
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Playit API query error: ${e.message}")
        }
        null
    }

    private fun parsePlayitRunData(jsonString: String): PlayitRunData? {
        try {
            val root = org.json.JSONObject(jsonString)
            if (root.optString("status") != "success") return null
            val data = root.optJSONObject("data") ?: return null
            val agentId = data.optString("agent_id")
            val accountStatus = data.optString("account_status")
            val tunnelsArray = data.optJSONArray("tunnels") ?: org.json.JSONArray()
            val tunnelsList = mutableListOf<PlayitTunnelInfo>()

            for (i in 0 until tunnelsArray.length()) {
                val item = tunnelsArray.getJSONObject(i)
                val id = item.optString("id")
                val name = item.optString("name")
                val assignedDomain = item.optString("assigned_domain")
                val customDomain = if (item.isNull("custom_domain")) null else item.optString("custom_domain")
                val proto = item.optString("proto")
                val localPort = item.optInt("local_port", 25565)

                val portObj = item.optJSONObject("port")
                val portFrom = portObj?.optInt("from", 25565) ?: 25565
                val portTo = portObj?.optInt("to", portFrom) ?: portFrom

                tunnelsList.add(
                    PlayitTunnelInfo(
                        id = id,
                        name = name,
                        assignedDomain = assignedDomain,
                        customDomain = customDomain,
                        portFrom = portFrom,
                        portTo = portTo,
                        proto = proto,
                        localPort = localPort
                    )
                )
            }

            return PlayitRunData(agentId, accountStatus, tunnelsList)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing Playit API response", e)
            return null
        }
    }
}

private data class PlayitTunnelInfo(
    val id: String,
    val name: String,
    val assignedDomain: String,
    val customDomain: String?,
    val portFrom: Int,
    val portTo: Int,
    val proto: String,
    val localPort: Int
)

private data class PlayitRunData(
    val agentId: String,
    val accountStatus: String,
    val tunnels: List<PlayitTunnelInfo>
)

