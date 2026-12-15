package com.devwithzachary.mineserve.ui.components

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.R
import androidx.compose.material3.ShapeDefaults
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.ui.theme.EmeraldPrimary
import com.devwithzachary.mineserve.ui.theme.GoldYellow
import com.devwithzachary.mineserve.ui.theme.RedstoneRed
import com.devwithzachary.mineserve.ui.theme.Slate800

@Composable
fun ResourceBar(
    label: String,
    currentValue: String,
    percentage: Float,
    modifier: Modifier = Modifier,
    activeColor: Color? = null
) {
    val animatedPercent by animateFloatAsState(
        targetValue = percentage.coerceIn(0f, 1f),
        label = "resourceBarPercent"
    )

    val barColor = activeColor ?: when {
        percentage > 0.85f -> RedstoneRed
        percentage > 0.70f -> GoldYellow
        else -> EmeraldPrimary
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = currentValue,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Slate800)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedPercent)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
fun RamSlider(
    allocatedMb: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true
) {
    val context = LocalContext.current
    val totalDeviceRamMb = getDeviceTotalMemoryMb(context)
    val maxAllocatableMb = getMaxAllocatableRamMb(totalDeviceRamMb)

    var textValue by remember(allocatedMb) { mutableStateOf(allocatedMb.toString()) }

    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    val steps = ((maxAllocatableMb - 512) / 256).coerceAtLeast(0)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(if (showTitle) R.string.ram_allocation_label else R.string.ram_current_allocation),
                style = if (showTitle) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = if (showTitle) colorScheme.onSurface else colorScheme.onSurfaceVariant
            )
            Text(
                text = if (allocatedMb >= 1024) String.format(java.util.Locale.US, "%.1f GB", allocatedMb / 1024.0) else "$allocatedMb MB",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = monoFont,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.ram_device_info_format, formatDeviceTotalRamGb(totalDeviceRamMb)),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))
        Slider(
            value = allocatedMb.coerceIn(512, maxAllocatableMb).toFloat(),
            onValueChange = {
                val rounded = (it.toInt() / 256) * 256
                onValueChange(rounded)
            },
            valueRange = 512f..maxAllocatableMb.toFloat(),
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = colorScheme.primary,
                activeTrackColor = colorScheme.primary,
                inactiveTrackColor = colorScheme.surfaceContainerHighest
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = textValue,
            onValueChange = { newText ->
                textValue = newText
                val parsed = newText.toIntOrNull()
                if (parsed != null && parsed >= 256) {
                    onValueChange(parsed)
                }
            },
            label = { Text(stringResource(R.string.ram_manual_label)) },
            placeholder = { Text(stringResource(R.string.ram_manual_placeholder)) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = monoFont),
            trailingIcon = {
                Text(
                    text = stringResource(R.string.ram_unit_mb),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp)
                )
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colorScheme.primary,
                unfocusedBorderColor = colorScheme.outlineVariant,
                focusedLabelColor = colorScheme.primary,
                unfocusedLabelColor = colorScheme.onSurfaceVariant,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface,
                unfocusedContainerColor = colorScheme.surfaceContainerLow,
                focusedContainerColor = colorScheme.surfaceContainerLow
            ),
            shape = ShapeDefaults.Medium,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

fun getDeviceTotalMemoryMb(context: Context): Long {
    val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    actManager?.getMemoryInfo(memInfo)
    return memInfo.totalMem / (1024 * 1024)
}

fun is32BitArmDevice(): Boolean {
    val primaryAbi = android.os.Build.SUPPORTED_ABIS?.firstOrNull() ?: return false
    return primaryAbi.contains("armeabi") || primaryAbi.contains("armv7")
}

fun getMaxAllocatableRamMb(totalDeviceRamMb: Long): Int {
    val reservedForAndroidMb = if (totalDeviceRamMb <= 3072L) 768L else 1024L
    val maxCapMb = if (is32BitArmDevice()) 1536L else 32768L
    val rawMax = (totalDeviceRamMb - reservedForAndroidMb).coerceIn(768L, maxCapMb).toInt()
    return ((rawMax / 256) * 256).coerceAtLeast(768)
}

fun getDefaultAllocatedRamMb(context: Context): Int {
    val totalMb = getDeviceTotalMemoryMb(context)
    val maxAllocatable = getMaxAllocatableRamMb(totalMb)
    val halfRamAligned = (((totalMb / 2) / 256) * 256).toInt()
    val defaultCapMb = if (is32BitArmDevice()) 1024 else 2048
    return halfRamAligned.coerceIn(768, defaultCapMb).coerceAtMost(maxAllocatable)
}

private fun formatDeviceTotalRamGb(totalDeviceRamMb: Long): String {
    val gb = totalDeviceRamMb / 1024.0
    val roundedTenths = kotlin.math.round(gb * 10.0) / 10.0
    return if (roundedTenths % 1.0 == 0.0) {
        "${roundedTenths.toInt()} GB"
    } else {
        String.format(java.util.Locale.US, "%.1f GB", roundedTenths)
    }
}
