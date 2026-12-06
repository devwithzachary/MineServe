package com.devwithzachary.mineserve.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure Kotlin Multiplatform QR matrix renderer styled with Material 3 tonal surfaces.
 */
@Composable
fun MineServeQrCode(
    width: Int,
    height: Int,
    modules: BooleanArray,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 184.dp,
    qrColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest
) {
    Surface(
        modifier = modifier.size(sizeDp),
        shape = ShapeDefaults.Large,
        color = containerColor,
        border = null
    ) {
        if (width <= 0 || height <= 0 || modules.size < width * height) {
            return@Surface
        }
        Box(
            modifier = Modifier.padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(sizeDp - 24.dp)) {
                val cellWidth = size.width / width.toFloat()
                val cellHeight = size.height / height.toFloat()
                for (y in 0 until height) {
                    val rowOffset = y * width
                    for (x in 0 until width) {
                        if (modules[rowOffset + x]) {
                            drawRect(
                                color = qrColor,
                                topLeft = Offset(x * cellWidth, y * cellHeight),
                                size = Size(cellWidth + 0.5f, cellHeight + 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}
