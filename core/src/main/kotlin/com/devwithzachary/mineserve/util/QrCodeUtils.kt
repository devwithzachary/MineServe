package com.devwithzachary.mineserve.util

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URLEncoder

data class QrMatrix(
    val width: Int,
    val height: Int,
    val modules: BooleanArray
) {
    fun get(x: Int, y: Int): Boolean = modules[y * width + x]

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QrMatrix) return false
        return width == other.width && height == other.height && modules.contentEquals(other.modules)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + modules.contentHashCode()
        return result
    }
}

object QrCodeUtils {

    fun encodeMatrix(content: String, margin: Int = 1): QrMatrix? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to margin,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
            val width = bitMatrix.width
            val height = bitMatrix.height
            val modules = BooleanArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    modules[offset + x] = bitMatrix.get(x, y)
                }
            }
            QrMatrix(width = width, height = height, modules = modules)
        } catch (_: Exception) {
            // Invalid or oversized QR payload returns null so callers can hide the preview.
            null
        }
    }

    fun generateSvg(content: String, margin: Int = 1): String {
        val matrix = encodeMatrix(content, margin) ?: return ""
        val path = StringBuilder()
        for (y in 0 until matrix.height) {
            var x = 0
            while (x < matrix.width) {
                if (!matrix.get(x, y)) {
                    x++
                    continue
                }
                val startX = x
                while (x < matrix.width && matrix.get(x, y)) {
                    x++
                }
                val runLength = x - startX
                path.append('M').append(startX).append(' ').append(y)
                    .append('h').append(runLength)
                    .append("v1h-").append(runLength).append('z')
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ${matrix.width} ${matrix.height}\" shape-rendering=\"crispEdges\" role=\"img\" aria-label=\"Server QR Code\"><path fill=\"currentColor\" d=\"$path\"/></svg>"
    }

    fun buildBedrockDeepLink(serverName: String, host: String, port: Int): String {
        val cleanName = serverName.ifBlank { "Minecraft Server" }
        val encodedName = URLEncoder.encode(cleanName, Charsets.UTF_8.name()).replace("+", "%20")
        return "minecraft://?addExternalServer=$encodedName|$host:$port"
    }

    fun buildInviteText(
        serverName: String,
        serverType: String,
        version: String,
        host: String,
        port: Int,
        isPublic: Boolean,
        methodLabel: String = if (isPublic) "Public Online Link" else "Local Network (LAN)",
        displayAddress: String = "$host:$port",
        bedrockPort: Int = port,
        includeJava: Boolean = true,
        includeBedrock: Boolean = true
    ): String {
        val lines = mutableListOf(
            "Join my Minecraft Server!",
            "",
            "Server: $serverName",
            "Engine: $serverType ($version)",
            "Network: $methodLabel",
            ""
        )
        if (includeJava) {
            lines.add("Java Edition Address: $displayAddress")
        }
        if (includeBedrock) {
            val bedrockLink = buildBedrockDeepLink(serverName, host, bedrockPort)
            lines.add("Bedrock Address: $host (Port: $bedrockPort)")
            lines.add("Bedrock 1-Tap Join Link: $bedrockLink")
        }
        lines.add("")
        lines.add("Hosted with MineServe")
        return lines.joinToString("\n")
    }
}
