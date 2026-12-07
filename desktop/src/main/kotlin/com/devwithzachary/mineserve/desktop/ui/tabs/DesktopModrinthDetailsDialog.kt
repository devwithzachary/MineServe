package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.api.ModrinthProjectDetails
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeRichText
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.model.PluginModEntry
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage

private object DesktopModrinthImageCache {
    private const val MAX_BYTES = 4 * 1024 * 1024
    private val cache = ConcurrentHashMap<String, ImageBitmap>()
    private val failed = ConcurrentHashMap.newKeySet<String>()

    fun get(url: String): ImageBitmap? = cache[url]

    suspend fun load(url: String): ImageBitmap? {
        cache[url]?.let { return it }
        if (failed.contains(url) || url.endsWith(".svg", ignoreCase = true)) return null
        val bitmap = withContext(Dispatchers.IO) { fetchBitmap(url) }
        if (bitmap != null) {
            cache[url] = bitmap
        } else {
            failed.add(url)
        }
        return bitmap
    }

    private fun fetchBitmap(url: String): ImageBitmap? {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MineServe/2.0")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
                runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }
                    .getOrElse { ImageIO.read(ByteArrayInputStream(bytes))?.toComposeImageBitmap() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}

@Composable
private fun DesktopRemoteBannerImage(
    imageUrl: String,
    alt: String,
    linkUrl: String?,
    onOpenUrl: (String) -> Unit
) {
    var bitmap by remember(imageUrl) { mutableStateOf(DesktopModrinthImageCache.get(imageUrl)) }
    LaunchedEffect(imageUrl) {
        if (bitmap == null) {
            bitmap = DesktopModrinthImageCache.load(imageUrl)
        }
    }
    bitmap?.let { img ->
        Image(
            bitmap = img,
            contentDescription = alt.ifBlank { null },
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .clip(ShapeDefaults.Small)
                .then(if (linkUrl != null) Modifier.clickable { onOpenUrl(linkUrl) } else Modifier)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopModrinthDetailsDialog(
    item: PluginModEntry,
    details: ModrinthProjectDetails?,
    isLoading: Boolean,
    isInstalling: Boolean,
    onInstall: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    val downloads = details?.downloads ?: item.downloads
    val followers = details?.followers ?: 0
    val statsParts = buildList {
        if (item.author.isNotBlank()) add("By ${item.author}")
        if (downloads > 0) add("${String.format(Locale.US, "%,d", downloads)} downloads")
        if (followers > 0) add("${String.format(Locale.US, "%,d", followers)} followers")
    }

    MineServeDialog(
        onDismissRequest = onDismiss,
        title = details?.title?.ifBlank { item.name } ?: item.name,
        icon = Icons.Rounded.Extension,
        confirmLabel = if (isInstalling) "Installing..." else "Install",
        dismissLabel = "Close",
        confirmEnabled = !isInstalling,
        onConfirm = onInstall
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (statsParts.isNotEmpty()) {
                Text(
                    text = statsParts.joinToString(" | "),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = monoFont,
                    color = colorScheme.onSurfaceVariant
                )
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            } else {
                val chips = ((details?.loaders ?: emptyList()) + (details?.categories ?: item.categories))
                    .distinct()
                    .take(8)
                if (chips.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        chips.forEach { tag ->
                            AssistChip(
                                onClick = {},
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = colorScheme.surfaceContainer,
                                    labelColor = colorScheme.primary
                                ),
                                border = null,
                                modifier = Modifier.height(26.dp)
                            )
                        }
                    }
                }

                val gameVersions = details?.gameVersions?.takeLast(8)?.reversed().orEmpty()
                if (gameVersions.isNotEmpty()) {
                    Text(
                        text = "Versions: ${gameVersions.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = monoFont,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                val summary = details?.description?.ifBlank { item.description } ?: item.description
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                }

                val bodyPreview = details?.body?.trim().orEmpty()
                if (bodyPreview.isNotBlank()) {
                    Surface(
                        shape = ShapeDefaults.Medium,
                        color = colorScheme.surfaceContainer,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MineServeRichText(
                            rawText = bodyPreview,
                            onOpenUrl = onOpenUrl,
                            modifier = Modifier.padding(12.dp),
                            imageSlot = { imgUrl, alt, linkUrl ->
                                DesktopRemoteBannerImage(
                                    imageUrl = imgUrl,
                                    alt = alt,
                                    linkUrl = linkUrl,
                                    onOpenUrl = onOpenUrl
                                )
                            }
                        )
                    }
                }

                val slug = details?.slug?.ifBlank { item.slug } ?: item.slug
                val links = buildList {
                    if (slug.isNotBlank()) add("Modrinth" to "https://modrinth.com/project/$slug")
                    details?.sourceUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                        ?.let { add("Source" to it) }
                    details?.wikiUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                        ?.let { add("Wiki" to it) }
                    details?.issuesUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                        ?.let { add("Issues" to it) }
                }
                if (links.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        links.forEach { (label, url) ->
                            TextButton(onClick = { onOpenUrl(url) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(label)
                            }
                        }
                    }
                }
            }
        }
    }
}
