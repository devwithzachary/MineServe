package com.devwithzachary.mineserve.repository

import com.devwithzachary.mineserve.core.CoreLog
import com.devwithzachary.mineserve.model.BannedIpEntry
import com.devwithzachary.mineserve.model.BannedPlayerEntry
import com.devwithzachary.mineserve.model.OpEntry
import com.devwithzachary.mineserve.model.ServerPlayerLists
import com.devwithzachary.mineserve.model.WhitelistEntry
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Shared file-backed player roster store (whitelist, ops, banned players, banned IPs)
 * used by both Android and Desktop so player list edits work when servers are offline.
 */
object PlayerListStore {

    private const val TAG = "PlayerListStore"
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun loadPlayerLists(serverDir: File): ServerPlayerLists {
        if (!serverDir.exists()) return ServerPlayerLists()
        return ServerPlayerLists(
            whitelist = loadWhitelist(serverDir),
            ops = loadOps(serverDir),
            bannedPlayers = loadBannedPlayers(serverDir),
            bannedIps = loadBannedIps(serverDir)
        )
    }

    private fun loadWhitelist(serverDir: File): List<WhitelistEntry> {
        val jsonFile = File(serverDir, "whitelist.json")
        if (jsonFile.exists() && jsonFile.length() > 0) {
            try {
                return json.decodeFromString<List<WhitelistEntry>>(jsonFile.readText())
            } catch (e: Exception) {
                CoreLog.w(TAG, "Failed parsing whitelist.json, trying fallback: ${e.message}")
            }
        }
        val txtFile = File(serverDir, "white-list.txt")
        if (txtFile.exists()) {
            return txtFile.readLines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .map { WhitelistEntry(name = it) }
        }
        return emptyList()
    }

    fun saveWhitelist(serverDir: File, list: List<WhitelistEntry>): Boolean {
        return try {
            serverDir.mkdirs()
            File(serverDir, "whitelist.json").writeText(json.encodeToString(list))
            val txtFile = File(serverDir, "white-list.txt")
            if (txtFile.exists()) {
                txtFile.writeText(list.joinToString("\n") { it.name })
            }
            true
        } catch (e: Exception) {
            CoreLog.e(TAG, "Failed saving whitelist in ${serverDir.name}", e)
            false
        }
    }

    private fun loadOps(serverDir: File): List<OpEntry> {
        val jsonFile = File(serverDir, "ops.json")
        if (jsonFile.exists() && jsonFile.length() > 0) {
            try {
                return json.decodeFromString<List<OpEntry>>(jsonFile.readText())
            } catch (e: Exception) {
                CoreLog.w(TAG, "Failed parsing ops.json, trying fallback: ${e.message}")
            }
        }
        val txtFile = File(serverDir, "ops.txt")
        if (txtFile.exists()) {
            return txtFile.readLines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .map { OpEntry(name = it, level = 4) }
        }
        return emptyList()
    }

    fun saveOps(serverDir: File, list: List<OpEntry>): Boolean {
        return try {
            serverDir.mkdirs()
            File(serverDir, "ops.json").writeText(json.encodeToString(list))
            val txtFile = File(serverDir, "ops.txt")
            if (txtFile.exists()) {
                txtFile.writeText(list.joinToString("\n") { it.name })
            }
            true
        } catch (e: Exception) {
            CoreLog.e(TAG, "Failed saving ops in ${serverDir.name}", e)
            false
        }
    }

    private fun loadBannedPlayers(serverDir: File): List<BannedPlayerEntry> {
        val jsonFile = File(serverDir, "banned-players.json")
        if (jsonFile.exists() && jsonFile.length() > 0) {
            try {
                return json.decodeFromString<List<BannedPlayerEntry>>(jsonFile.readText())
            } catch (e: Exception) {
                CoreLog.w(TAG, "Failed parsing banned-players.json, trying fallback: ${e.message}")
            }
        }
        val txtFile = File(serverDir, "banned-players.txt")
        if (txtFile.exists()) {
            return txtFile.readLines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .map { line ->
                    val parts = line.split("|")
                    if (parts.size >= 5) {
                        BannedPlayerEntry(
                            name = parts[0],
                            created = parts[1],
                            source = parts[2],
                            expires = parts[3],
                            reason = parts[4]
                        )
                    } else {
                        BannedPlayerEntry(name = line)
                    }
                }
        }
        return emptyList()
    }

    fun saveBannedPlayers(serverDir: File, list: List<BannedPlayerEntry>): Boolean {
        return try {
            serverDir.mkdirs()
            File(serverDir, "banned-players.json").writeText(json.encodeToString(list))
            val txtFile = File(serverDir, "banned-players.txt")
            if (txtFile.exists()) {
                txtFile.writeText(list.joinToString("\n") { it.name })
            }
            true
        } catch (e: Exception) {
            CoreLog.e(TAG, "Failed saving banned players in ${serverDir.name}", e)
            false
        }
    }

    private fun loadBannedIps(serverDir: File): List<BannedIpEntry> {
        val jsonFile = File(serverDir, "banned-ips.json")
        if (jsonFile.exists() && jsonFile.length() > 0) {
            try {
                return json.decodeFromString<List<BannedIpEntry>>(jsonFile.readText())
            } catch (e: Exception) {
                CoreLog.w(TAG, "Failed parsing banned-ips.json, trying fallback: ${e.message}")
            }
        }
        val txtFile = File(serverDir, "banned-ips.txt")
        if (txtFile.exists()) {
            return txtFile.readLines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .map { line ->
                    val parts = line.split("|")
                    if (parts.size >= 5) {
                        BannedIpEntry(
                            ip = parts[0],
                            created = parts[1],
                            source = parts[2],
                            expires = parts[3],
                            reason = parts[4]
                        )
                    } else {
                        BannedIpEntry(ip = line)
                    }
                }
        }
        return emptyList()
    }

    fun saveBannedIps(serverDir: File, list: List<BannedIpEntry>): Boolean {
        return try {
            serverDir.mkdirs()
            File(serverDir, "banned-ips.json").writeText(json.encodeToString(list))
            val txtFile = File(serverDir, "banned-ips.txt")
            if (txtFile.exists()) {
                txtFile.writeText(list.joinToString("\n") { it.ip })
            }
            true
        } catch (e: Exception) {
            CoreLog.e(TAG, "Failed saving banned IPs in ${serverDir.name}", e)
            false
        }
    }

    fun addWhitelistPlayer(serverDir: File, name: String, uuid: String = ""): Boolean {
        val current = loadPlayerLists(serverDir).whitelist.toMutableList()
        if (current.none { it.name.equals(name, ignoreCase = true) }) {
            current.add(WhitelistEntry(uuid = uuid, name = name))
            return saveWhitelist(serverDir, current)
        }
        return true
    }

    fun removeWhitelistPlayer(serverDir: File, name: String): Boolean {
        val current = loadPlayerLists(serverDir).whitelist.filterNot { it.name.equals(name, ignoreCase = true) }
        return saveWhitelist(serverDir, current)
    }

    fun addOp(serverDir: File, name: String, level: Int = 4, uuid: String = ""): Boolean {
        val current = loadPlayerLists(serverDir).ops.toMutableList()
        current.removeAll { it.name.equals(name, ignoreCase = true) }
        current.add(OpEntry(uuid = uuid, name = name, level = level))
        return saveOps(serverDir, current)
    }

    fun removeOp(serverDir: File, name: String): Boolean {
        val current = loadPlayerLists(serverDir).ops.filterNot { it.name.equals(name, ignoreCase = true) }
        return saveOps(serverDir, current)
    }

    fun addBannedPlayer(
        serverDir: File,
        name: String,
        reason: String = "Banned by an operator.",
        uuid: String = ""
    ): Boolean {
        val current = loadPlayerLists(serverDir).bannedPlayers.toMutableList()
        current.removeAll { it.name.equals(name, ignoreCase = true) }
        current.add(BannedPlayerEntry(uuid = uuid, name = name, reason = reason))
        return saveBannedPlayers(serverDir, current)
    }

    fun removeBannedPlayer(serverDir: File, name: String): Boolean {
        val current = loadPlayerLists(serverDir).bannedPlayers.filterNot { it.name.equals(name, ignoreCase = true) }
        return saveBannedPlayers(serverDir, current)
    }

    fun addBannedIp(serverDir: File, ip: String, reason: String = "Banned by an operator."): Boolean {
        val current = loadPlayerLists(serverDir).bannedIps.toMutableList()
        current.removeAll { it.ip.equals(ip, ignoreCase = true) }
        current.add(BannedIpEntry(ip = ip, reason = reason))
        return saveBannedIps(serverDir, current)
    }

    fun removeBannedIp(serverDir: File, ip: String): Boolean {
        val current = loadPlayerLists(serverDir).bannedIps.filterNot { it.ip.equals(ip, ignoreCase = true) }
        return saveBannedIps(serverDir, current)
    }
}
