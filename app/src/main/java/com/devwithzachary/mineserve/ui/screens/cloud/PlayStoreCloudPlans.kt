package com.devwithzachary.mineserve.ui.screens.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.cloud.CloudAccountProfile
import com.devwithzachary.mineserve.cloud.CloudPricing
import com.devwithzachary.mineserve.cloud.billing.CloudBillingOffer
import com.devwithzachary.mineserve.cloud.billing.CloudBillingProducts
import com.devwithzachary.mineserve.cloud.billing.CloudBillingState
import com.devwithzachary.mineserve.designsystem.components.MineServeCard

@Composable
internal fun PlayStorePlansSection(
    billingState: CloudBillingState,
    selectedInterval: String,
    onSelectInterval: (String) -> Unit,
    isSignedIn: Boolean,
    profile: CloudAccountProfile?,
    purchaseBusy: Boolean,
    feedbackMessage: String?,
    feedbackIsError: Boolean,
    onSubscribeOffer: (CloudBillingOffer) -> Unit,
    onRestorePurchases: () -> Unit
) {
    val fallback = remember { CloudPricing.playStoreFallback() }
    val isYearly = selectedInterval == "yearly"
    val plusBasePlanId = if (isYearly) CloudBillingProducts.BASE_PLAN_PLUS_YEARLY else CloudBillingProducts.BASE_PLAN_PLUS_MONTHLY
    val proBasePlanId = if (isYearly) CloudBillingProducts.BASE_PLAN_PRO_YEARLY else CloudBillingProducts.BASE_PLAN_PRO_MONTHLY

    val plusOffer = billingState.offers.firstOrNull {
        it.productId == CloudBillingProducts.PRODUCT_PLUS && it.basePlanId == plusBasePlanId
    }
    val proOffer = billingState.offers.firstOrNull {
        it.productId == CloudBillingProducts.PRODUCT_PRO && it.basePlanId == proBasePlanId
    }

    val plusPrice = plusOffer?.formattedPrice
        ?: if (isYearly) fallback.plusYearly else fallback.plusMonthly
    val proPrice = proOffer?.formattedPrice
        ?: if (isYearly) fallback.proYearly else fallback.proMonthly
    val intervalSuffix = if (isYearly) "/ yr" else "/ mo"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Plans & Google Play Billing",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (isSignedIn) {
            TextButton(
                onClick = onRestorePurchases,
                enabled = !purchaseBusy && billingState.isReady
            ) {
                Text("Restore")
            }
        }
    }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = !isYearly,
            onClick = { onSelectInterval("monthly") },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
        ) {
            Text("Monthly")
        }
        SegmentedButton(
            selected = isYearly,
            onClick = { onSelectInterval("yearly") },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
        ) {
            Text("Yearly (Save ~17%)")
        }
    }

    if (!isSignedIn) {
        Text(
            text = "Sign in with your email above first to subscribe with Google Play and link your plan across Android and Desktop.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    billingState.errorMessage?.let { err ->
        Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }

    feedbackMessage?.let { msg ->
        Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = if (feedbackIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
    }

    val currentTier = profile?.tier?.uppercase() ?: "FREE"
    val isPlayManaged = profile?.billingProvider == "google_play"

    if (currentTier == "FREE") {
        CloudPlanCard(
            title = "Free Forever",
            price = "${fallback.free} / month",
            subtitle = "Everything local in MineServe",
            isCurrent = true,
            features = listOf(
                "Unlimited Java & Bedrock servers",
                "Built-in Bore, Playit.gg & router UPnP",
                "Local Wi-Fi Web Admin & Live Map",
                "Local backups & self-hosted WebDAV"
            )
        )
    }

    val plusTrialText = plusOffer?.trialLabel ?: "7-day free trial"
    CloudPlanCard(
        title = "MineServe Plus ($plusTrialText)",
        price = "$plusPrice $intervalSuffix",
        subtitle = "$plusTrialText for new subscribers, cancel anytime in Google Play",
        highlighted = true,
        isCurrent = currentTier == "PLUS",
        features = listOf(
            "1 custom *.play.mineserve.app address",
            "Remote Web Admin & Live Map access",
            "10 GB encrypted Cloudflare R2 backups",
            "Multi-region low-latency relays (US, UK, EU, AP)"
        ),
        actionContent = if (isSignedIn && currentTier == "FREE") {
            {
                Button(
                    onClick = { plusOffer?.let(onSubscribeOffer) },
                    enabled = !purchaseBusy && plusOffer != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = ShapeDefaults.Medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (purchaseBusy) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (plusOffer != null) "Start $plusTrialText" else "Loading Play Store Price...",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            null
        }
    )

    val canUpgradeToPro = isSignedIn && (currentTier == "FREE" || (currentTier == "PLUS" && isPlayManaged))
    CloudPlanCard(
        title = "MineServe Pro",
        price = "$proPrice $intervalSuffix",
        subtitle = "For communities & creators",
        isCurrent = currentTier == "PRO",
        features = listOf(
            "Up to 3 custom addresses",
            "Short *.playms.uk addresses (e.g. smp.playms.uk)",
            "50 GB encrypted Cloudflare R2 backups",
            "Custom domain CNAME / SRV support"
        ),
        actionContent = if (canUpgradeToPro) {
            {
                FilledTonalButton(
                    onClick = { proOffer?.let(onSubscribeOffer) },
                    enabled = !purchaseBusy && proOffer != null,
                    shape = ShapeDefaults.Medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            proOffer == null -> "Loading Play Store Price..."
                            currentTier == "PLUS" -> "Upgrade to Pro ($proPrice $intervalSuffix)"
                            else -> "Subscribe to Pro ($proPrice $intervalSuffix)"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            null
        }
    )
}

@Composable
internal fun CloudPlanCard(
    title: String,
    price: String,
    subtitle: String,
    features: List<String>,
    highlighted: Boolean = false,
    isCurrent: Boolean = false,
    actionContent: (@Composable () -> Unit)? = null
) {
    MineServeCard(
        containerColor = if (highlighted) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isCurrent) {
                    Surface(
                        shape = ShapeDefaults.Small,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "CURRENT",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = price,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                features.forEach { feat ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = feat,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (actionContent != null) {
                Spacer(modifier = Modifier.height(4.dp))
                actionContent()
            }
        }
    }
}
