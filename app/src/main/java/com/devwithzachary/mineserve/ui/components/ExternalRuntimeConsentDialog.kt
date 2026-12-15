package com.devwithzachary.mineserve.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.devwithzachary.mineserve.R
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.ui.preview.MineServePreviewContainer
import com.devwithzachary.mineserve.ui.preview.MineServeScreenPreviews

@Composable
fun ExternalRuntimeConsentDialog(
    title: String,
    acceptLabel: String,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    additionalNote: String? = null,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val extColors = LocalMineServeColors.current

    Dialog(onDismissRequest = onDecline) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = extColors.warning,
                    modifier = Modifier.size(32.dp)
                )

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.runtime_consent_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = ShapeDefaults.Medium,
                    color = extColors.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.runtime_consent_fdroid_bypass),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = extColors.onWarningContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                if (!additionalNote.isNullOrBlank()) {
                    Text(
                        text = additionalNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = stringResource(R.string.runtime_consent_alternative),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = onDecline,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.surfaceContainerHighest,
                            contentColor = colorScheme.onSurface
                        ),
                        shape = ShapeDefaults.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.runtime_consent_decline_btn),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    FilledTonalButton(
                        onClick = onAccept,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ),
                        shape = ShapeDefaults.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = acceptLabel,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@MineServeScreenPreviews
@Composable
private fun ExternalRuntimeConsentDialogPreview() {
    MineServePreviewContainer {
        ExternalRuntimeConsentDialog(
            title = stringResource(R.string.runtime_consent_title),
            acceptLabel = stringResource(R.string.runtime_consent_accept_btn),
            onAccept = {},
            onDecline = {}
        )
    }
}
