package com.devwithzachary.mineserve.cloud.billing

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private class FossCloudBillingBridge : CloudBillingBridge {
    private val _state = MutableStateFlow(CloudBillingState())
    override val isPlayBillingSupported: Boolean = false
    override val state: StateFlow<CloudBillingState> = _state.asStateFlow()

    override fun connect(onPurchaseCompleted: (CloudPurchasePayload) -> Unit) = Unit

    override fun launchSubscriptionPurchase(
        activity: Activity,
        offer: CloudBillingOffer,
        obfuscatedAccountId: String,
        existingPurchaseToken: String?
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Google Play Billing is not included in FOSS builds."))

    override fun queryActivePurchases(onResult: (List<CloudPurchasePayload>) -> Unit) {
        onResult(emptyList())
    }

    override fun acknowledgePurchase(purchaseToken: String) = Unit

    override fun manageSubscriptionUrl(productId: String?): String = "https://cloud.mineserve.app"

    override fun disconnect() = Unit
}

object CloudBillingBridgeFactory {
    fun create(context: Context): CloudBillingBridge = FossCloudBillingBridge()
}
