package com.devwithzachary.mineserve.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.devwithzachary.mineserve.R
import com.devwithzachary.mineserve.designsystem.components.MineServeWarningBanner

@Composable
fun TunnelSecurityWarningCard(
    modifier: Modifier = Modifier,
    prefKey: String = "tunnel_security_warning_dismissed"
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mineserve_ui_prefs", Context.MODE_PRIVATE) }
    var isDismissed by remember { mutableStateOf(prefs.getBoolean(prefKey, false)) }

    AnimatedVisibility(
        visible = !isDismissed,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        MineServeWarningBanner(
            message = stringResource(R.string.tunnel_security_warning),
            onDismiss = {
                isDismissed = true
                prefs.edit().putBoolean(prefKey, true).apply()
            }
        )
    }
}
