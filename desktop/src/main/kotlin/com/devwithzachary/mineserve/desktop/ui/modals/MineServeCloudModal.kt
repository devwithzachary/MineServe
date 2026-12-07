package com.devwithzachary.mineserve.desktop.ui.modals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeCompactTextField
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.ui.DesktopModal
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun MineServeCloudModal(viewModel: DesktopViewModel) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val monoFont = LocalMineServeMonoFontFamily.current

    val cloudStatusVersion by viewModel.cloudManager.statusVersion.collectAsState()
    var linked by remember(cloudStatusVersion) { mutableStateOf(viewModel.cloudManager.isLinked) }
    val claimedSubdomains = remember(cloudStatusVersion) { viewModel.cloudManager.getClaimedSubdomains() }
    var emailInput by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }
    var otpCode by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }

    LaunchedEffect(linked) {
        if (linked) {
            viewModel.cloudManager.refreshProfile()
        }
    }

    DesktopM3ModalSurface(width = 700.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Cloud, contentDescription = null, tint = colorScheme.tertiary, modifier = Modifier.size(26.dp))
                Column {
                    Text(
                        text = "MineServe Cloud",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "Custom .play.mineserve.app / .playms.uk Domains, Relays & Encrypted R2 Backups",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = { viewModel.openModal(DesktopModal.NONE) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        MineServeCard(
            containerColor = colorScheme.surfaceContainer,
            shape = ShapeDefaults.Large,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (linked) {
                val cloudStatus = viewModel.cloudManager.toStatusJson()
                val cloudEmail = cloudStatus.optString("email", "")
                val cloudTier = cloudStatus.optString("tier", "FREE").uppercase(Locale.US)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = cloudEmail,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                        Surface(
                            shape = ShapeDefaults.Small,
                            color = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer,
                            border = null
                        ) {
                            Text(
                                text = "$cloudTier TIER",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (claimedSubdomains.isNotEmpty()) {
                            Text(
                                text = "Claimed Addresses: ${claimedSubdomains.joinToString(", ") { it.hostname }}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = monoFont,
                                color = colorScheme.tertiary
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                viewModel.scope.launch {
                                    viewModel.cloudManager.refreshProfile()
                                    viewModel.showToast("Refreshed cloud account status")
                                }
                            },
                            shape = ShapeDefaults.Small
                        ) {
                            Text("Refresh Plan")
                        }
                        FilledTonalButton(
                            onClick = {
                                viewModel.cloudManager.signOut()
                                linked = false
                                viewModel.showToast("Signed out of MineServe Cloud")
                            },
                            shape = ShapeDefaults.Small,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            )
                        ) {
                            Text("Sign Out")
                        }
                    }
                }
            } else {
                Text(
                    text = "Sign In or Link Account (6-Digit Email Code)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    MineServeCompactTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = "Email Address",
                        placeholder = "you@example.com",
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            viewModel.scope.launch {
                                viewModel.cloudManager.requestEmailOtp(emailInput).fold(
                                    onSuccess = {
                                        otpSent = true
                                        statusMsg = "Sent 6-digit verification code to $emailInput"
                                    },
                                    onFailure = { err -> statusMsg = err.message ?: "Failed to send code" }
                                )
                            }
                        },
                        shape = ShapeDefaults.Medium,
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text("Send Code")
                    }
                }
                if (otpSent) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        MineServeCompactTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it },
                            label = "6-Digit Verification Code",
                            placeholder = "123456",
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                viewModel.scope.launch {
                                    viewModel.cloudManager.verifyEmailOtp(emailInput, otpCode).fold(
                                        onSuccess = {
                                            linked = true
                                            statusMsg = "Signed in!"
                                        },
                                        onFailure = { err -> statusMsg = err.message ?: "Verification failed" }
                                    )
                                }
                            },
                            shape = ShapeDefaults.Medium,
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text("Verify & Link")
                        }
                    }
                }
                if (statusMsg.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = colorScheme.tertiary)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val pricing = remember { desktopCloudPricingForLocale(Locale.getDefault()) }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            MineServeCard(
                containerColor = colorScheme.surfaceContainer,
                shape = ShapeDefaults.Large,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("MineServe Plus", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = ShapeDefaults.Small,
                        color = colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "7-DAY FREE TRIAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "${pricing.plusMonthly} / mo (or ${pricing.plusYearly} / yr)",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = monoFont),
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text("- 1 Custom *.play.mineserve.app Address (Port 25565)", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                Text("- Remote HTTPS Web Admin & Live Map (*.panel.mineserve.app)", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                Text("- 10 GB Encrypted Cloudflare R2 Cloud Backups", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                Text("- Multi-Region Low-Latency Relays (US, UK, EU, AP)", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
            MineServeCard(
                containerColor = colorScheme.surfaceContainer,
                shape = ShapeDefaults.Large,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("MineServe Pro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "${pricing.proMonthly} / mo (or ${pricing.proYearly} / yr)",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = monoFont),
                    fontWeight = FontWeight.Bold,
                    color = extended.warning
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text("- Up to 3 Custom Addresses", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                Text("- Short *.playms.uk Addresses or Custom Domain (CNAME / SRV)", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                Text("- 50 GB Encrypted Cloudflare R2 Cloud Backups", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                Text("- Simultaneous Java TCP + Bedrock UDP Relays", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "MineServe is 100% free and GPL-3.0 open source. Optional Cloud plans fund ongoing development.",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = { viewModel.openUrlInBrowser("https://cloud.mineserve.app") },
                shape = ShapeDefaults.Medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.tertiary,
                    contentColor = colorScheme.onTertiary
                )
            ) {
                Text("Start 7-Day Free Trial (cloud.mineserve.app)")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private data class DesktopCloudPricing(
    val plusMonthly: String,
    val plusYearly: String,
    val proMonthly: String,
    val proYearly: String
)

private fun desktopCloudPricingForLocale(locale: Locale): DesktopCloudPricing {
    val euroCountries = setOf(
        "AT", "BE", "CY", "DE", "EE", "ES", "FI", "FR", "GR", "HR",
        "IE", "IT", "LT", "LU", "LV", "MT", "NL", "PT", "SI", "SK"
    )
    return when (locale.country.uppercase(Locale.US)) {
        "US" -> DesktopCloudPricing("$3.99", "$39.99", "$8.99", "$89.99")
        "CA" -> DesktopCloudPricing("CA$5.49", "CA$54.99", "CA$12.49", "CA$124.99")
        "AU" -> DesktopCloudPricing("A$5.99", "A$59.99", "A$13.99", "A$139.99")
        "NZ" -> DesktopCloudPricing("NZ$6.49", "NZ$64.99", "NZ$14.99", "NZ$149.99")
        "BR" -> DesktopCloudPricing("R$21.90", "R$219", "R$49.90", "R$499")
        "IN" -> DesktopCloudPricing("₹319", "₹3,190", "₹749", "₹7,490")
        "JP" -> DesktopCloudPricing("¥590", "¥5,900", "¥1,390", "¥13,900")
        "PL" -> DesktopCloudPricing("14.99 zł", "149.99 zł", "34.99 zł", "349.99 zł")
        "SE" -> DesktopCloudPricing("39 kr", "399 kr", "89 kr", "899 kr")
        in euroCountries -> DesktopCloudPricing("€3.49", "€34.99", "€7.99", "€79.99")
        else -> DesktopCloudPricing("£2.99", "£29.99", "£6.99", "£69.99")
    }
}

