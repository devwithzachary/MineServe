package com.devwithzachary.mineserve.cloud.billing

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow

object CloudBillingProducts {
    const val PRODUCT_PLUS = "mineserve_plus"
    const val BASE_PLAN_PLUS_MONTHLY = "plus-monthly"
    const val BASE_PLAN_PLUS_YEARLY = "plus-yearly"

    const val PRODUCT_PRO = "mineserve_pro"
    const val BASE_PLAN_PRO_MONTHLY = "pro-monthly"
    const val BASE_PLAN_PRO_YEARLY = "pro-yearly"

    val ALL_SUBSCRIPTION_IDS = listOf(PRODUCT_PLUS, PRODUCT_PRO)
}

data class CloudBillingOffer(
    val productId: String,
    val basePlanId: String,
    val offerToken: String,
    val tier: String,
    val billingInterval: String,
    val formattedPrice: String,
    val hasFreeTrial: Boolean,
    val trialLabel: String? = null
)

data class CloudPurchasePayload(
    val purchaseToken: String,
    val productId: String,
    val basePlanId: String? = null
)

data class CloudBillingState(
    val isReady: Boolean = false,
    val isLoading: Boolean = false,
    val offers: List<CloudBillingOffer> = emptyList(),
    val errorMessage: String? = null
)

interface CloudBillingBridge {
    val isPlayBillingSupported: Boolean
    val state: StateFlow<CloudBillingState>

    fun connect(onPurchaseCompleted: (CloudPurchasePayload) -> Unit)

    fun launchSubscriptionPurchase(
        activity: Activity,
        offer: CloudBillingOffer,
        obfuscatedAccountId: String,
        existingPurchaseToken: String? = null
    ): Result<Unit>

    fun queryActivePurchases(onResult: (List<CloudPurchasePayload>) -> Unit)

    fun acknowledgePurchase(purchaseToken: String)

    fun manageSubscriptionUrl(productId: String?): String

    fun disconnect()
}
