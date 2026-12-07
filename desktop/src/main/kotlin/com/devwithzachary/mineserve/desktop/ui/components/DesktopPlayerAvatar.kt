package com.devwithzachary.mineserve.desktop.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.model.getPlayerAvatarFallbackUrl
import com.devwithzachary.mineserve.model.getPlayerAvatarUrl
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class DesktopAvatarCacheEntry(
    val bitmap: ImageBitmap? = null,
    val failedAtMs: Long = 0L
)

private object DesktopPlayerAvatarCache {
    private const val RETRY_COOLDOWN_MS = 60_000L
    private val entries = ConcurrentHashMap<String, DesktopAvatarCacheEntry>()

    fun getCached(key: String): ImageBitmap? = entries[key]?.bitmap

    fun shouldSkipFetch(key: String): Boolean {
        val entry = entries[key] ?: return false
        if (entry.bitmap != null) return true
        return System.currentTimeMillis() - entry.failedAtMs < RETRY_COOLDOWN_MS
    }

    suspend fun load(username: String, uuid: String?): ImageBitmap? {
        val key = "${username.trim().lowercase(Locale.US)}|${uuid.orEmpty().trim().lowercase(Locale.US)}"
        entries[key]?.bitmap?.let { return it }
        if (shouldSkipFetch(key)) return null

        val primary = getPlayerAvatarUrl(username, uuid)
        val fallback = getPlayerAvatarFallbackUrl(username, uuid)
        val decoded = withContext(Dispatchers.IO) {
            fetchBitmap(primary) ?: fetchBitmap(fallback)
        }
        entries[key] = if (decoded != null) {
            DesktopAvatarCacheEntry(bitmap = decoded)
        } else {
            DesktopAvatarCacheEntry(failedAtMs = System.currentTimeMillis())
        }
        return decoded
    }

    private fun fetchBitmap(urlStr: String): ImageBitmap? {
        if (urlStr.isBlank()) return null
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MineServe/2.0")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isEmpty()) return null
                ImageIO.read(ByteArrayInputStream(bytes))?.toComposeImageBitmap()
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}

@Composable
fun DesktopPlayerAvatar(
    username: String,
    uuid: String? = null,
    isOp: Boolean = false,
    isIpBan: Boolean = false,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val cacheKey = remember(username, uuid) {
        "${username.trim().lowercase(Locale.US)}|${uuid.orEmpty().trim().lowercase(Locale.US)}"
    }
    var bitmap by remember(cacheKey, isIpBan) {
        mutableStateOf(if (isIpBan) null else DesktopPlayerAvatarCache.getCached(cacheKey))
    }

    LaunchedEffect(cacheKey, isIpBan) {
        if (!isIpBan && bitmap == null) {
            bitmap = DesktopPlayerAvatarCache.load(username, uuid)
        }
    }

    Surface(
        shape = ShapeDefaults.Small,
        color = if (isOp) extended.warningContainer else colorScheme.secondaryContainer,
        contentColor = if (isOp) extended.onWarningContainer else colorScheme.onSecondaryContainer,
        border = null,
        modifier = modifier.size(size)
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = username,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = username.take(1).uppercase(Locale.US),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
