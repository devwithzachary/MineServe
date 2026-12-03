package com.devwithzachary.mineserve.cloud.billing

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GooglePlayBillingBridge(
    private val context: Context
) : CloudBillingBridge, PurchasesUpdatedListener {

    companion object {
        private const val TAG = "GooglePlayBillingBridge"
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(CloudBillingState(isLoading = true))
    override val isPlayBillingSupported: Boolean = true
    override val state: StateFlow<CloudBillingState> = _state.asStateFlow()

    private var productDetailsMap: Map<String, ProductDetails> = emptyMap()
    private var purchaseCallback: ((CloudPurchasePayload) -> Unit)? = null
    private var billingClient: BillingClient? = null

    private fun getOrCreateBillingClient(): BillingClient {
        billingClient?.let { return it }
        return BillingClient.newBuilder(appContext)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .enablePrepaidPlans()
                    .build()
            )
            .enableAutoServiceReconnection()
            .build()
            .also { billingClient = it }
    }

    override fun connect(onPurchaseCompleted: (CloudPurchasePayload) -> Unit) {
        purchaseCallback = onPurchaseCompleted
        val client = getOrCreateBillingClient()
        if (client.isReady) {
            querySubscriptionProducts()
            return
        }
        _state.value = _state.value.copy(isLoading = true, errorMessage = null)
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    querySubscriptionProducts()
                } else {
                    Log.w(TAG, "Billing setup failed (${result.responseCode}): ${result.debugMessage}")
                    _state.value = _state.value.copy(
                        isReady = false,
                        isLoading = false,
                        errorMessage = result.debugMessage.ifBlank { "Google Play Billing is unavailable on this device." }
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.value = _state.value.copy(isReady = false, isLoading = false)
            }
        })
    }

    private fun querySubscriptionProducts(attempt: Int = 0) {
        val client = billingClient ?: return
        if (!client.isReady) return

        val productList = CloudBillingProducts.ALL_SUBSCRIPTION_IDS.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        client.queryProductDetailsAsync(params) { result, queryResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                val isTransient = result.responseCode == BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE ||
                    result.responseCode == BillingClient.BillingResponseCode.SERVICE_DISCONNECTED ||
                    result.responseCode == BillingClient.BillingResponseCode.NETWORK_ERROR ||
                    result.responseCode == BillingClient.BillingResponseCode.ERROR
                if (isTransient && attempt < 2) {
                    val delayMs = if (attempt == 0) 1500L else 3000L
                    mainHandler.postDelayed({ querySubscriptionProducts(attempt + 1) }, delayMs)
                    return@queryProductDetailsAsync
                }
                val friendlyMessage = if (isTransient) {
                    "Google Play Billing is temporarily unavailable. Please try again in a moment."
                } else {
                    result.debugMessage.ifBlank { "Unable to load Google Play subscription plans." }
                }
                _state.value = _state.value.copy(
                    isReady = true,
                    isLoading = false,
                    errorMessage = friendlyMessage
                )
                return@queryProductDetailsAsync
            }

            val detailsList = queryResult.productDetailsList
            productDetailsMap = detailsList.associateBy { it.productId }
            val offers = extractBestOffers(detailsList)
            _state.value = CloudBillingState(
                isReady = true,
                isLoading = false,
                offers = offers,
                errorMessage = null
            )
        }
    }

    private fun extractBestOffers(detailsList: List<ProductDetails>): List<CloudBillingOffer> {
        val result = mutableListOf<CloudBillingOffer>()
        for (details in detailsList) {
            val tier = if (details.productId == CloudBillingProducts.PRODUCT_PRO) "PRO" else "PLUS"
            val subscriptionOffers = details.subscriptionOfferDetails.orEmpty()
            val grouped = subscriptionOffers.groupBy { it.basePlanId }
            for ((basePlanId, candidates) in grouped) {
                val chosen = candidates.firstOrNull { offer ->
                    offer.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L }
                } ?: candidates.firstOrNull() ?: continue

                val phases = chosen.pricingPhases.pricingPhaseList
                val freePhase = phases.firstOrNull { it.priceAmountMicros == 0L }
                val paidPhase = phases.lastOrNull { it.priceAmountMicros > 0L } ?: phases.lastOrNull() ?: continue
                val interval = if (basePlanId.contains("yearly", ignoreCase = true)) "yearly" else "monthly"

                result += CloudBillingOffer(
                    productId = details.productId,
                    basePlanId = basePlanId,
                    offerToken = chosen.offerToken,
                    tier = tier,
                    billingInterval = interval,
                    formattedPrice = paidPhase.formattedPrice,
                    hasFreeTrial = freePhase != null,
                    trialLabel = freePhase?.let { formatTrialPeriod(it.billingPeriod) }
                )
            }
        }
        return result
    }

    private fun formatTrialPeriod(isoPeriod: String): String {
        return when (isoPeriod.uppercase()) {
            "P7D", "P1W" -> "7-day free trial"
            "P14D", "P2W" -> "14-day free trial"
            "P1M" -> "1-month free trial"
            else -> "Free trial included"
        }
    }

    override fun launchSubscriptionPurchase(
        activity: Activity,
        offer: CloudBillingOffer,
        obfuscatedAccountId: String,
        existingPurchaseToken: String?
    ): Result<Unit> {
        val client = billingClient
        if (client == null || !client.isReady) {
            return Result.failure(IllegalStateException("Google Play Billing is not ready yet. Please try again."))
        }
        val details = productDetailsMap[offer.productId]
            ?: return Result.failure(IllegalStateException("Subscription product '${offer.productId}' was not found in Play Store."))

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offer.offerToken)
            .build()

        val flowBuilder = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(obfuscatedAccountId.take(64))

        if (!existingPurchaseToken.isNullOrBlank()) {
            flowBuilder.setSubscriptionUpdateParams(
                BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                    .setOldPurchaseToken(existingPurchaseToken)
                    .setSubscriptionReplacementMode(
                        BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
                    )
                    .build()
            )
        }

        val launchResult = client.launchBillingFlow(activity, flowBuilder.build())
        return if (launchResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            Result.failure(
                IllegalStateException(
                    launchResult.debugMessage.ifBlank { "Unable to start Google Play checkout (code ${launchResult.responseCode})." }
                )
            )
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    val productId = purchase.products.firstOrNull() ?: continue
                    val matchedOffer = _state.value.offers.firstOrNull { it.productId == productId }
                    purchaseCallback?.invoke(
                        CloudPurchasePayload(
                            purchaseToken = purchase.purchaseToken,
                            productId = productId,
                            basePlanId = matchedOffer?.basePlanId
                        )
                    )
                }
            }
        } else if (result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) {
            Log.w(TAG, "Purchase update error (${result.responseCode}): ${result.debugMessage}")
            _state.value = _state.value.copy(
                errorMessage = result.debugMessage.ifBlank { "Purchase did not complete (code ${result.responseCode})." }
            )
        }
    }

    override fun queryActivePurchases(onResult: (List<CloudPurchasePayload>) -> Unit) {
        val client = billingClient
        if (client == null || !client.isReady) {
            onResult(emptyList())
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                onResult(emptyList())
                return@queryPurchasesAsync
            }
            val active = purchases
                .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .mapNotNull { p ->
                    val pid = p.products.firstOrNull() ?: return@mapNotNull null
                    CloudPurchasePayload(
                        purchaseToken = p.purchaseToken,
                        productId = pid,
                        basePlanId = null
                    )
                }
            onResult(active)
        }
    }

    override fun acknowledgePurchase(purchaseToken: String) {
        val client = billingClient
        if (client == null || !client.isReady || purchaseToken.isBlank()) return
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchaseToken)
            .build()
        client.acknowledgePurchase(params) { result ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "Acknowledge failed (${result.responseCode}): ${result.debugMessage}")
            }
        }
    }

    override fun manageSubscriptionUrl(productId: String?): String {
        val pkg = Uri.encode(appContext.packageName)
        return if (!productId.isNullOrBlank()) {
            "https://play.google.com/store/account/subscriptions?sku=${Uri.encode(productId)}&package=$pkg"
        } else {
            "https://play.google.com/store/account/subscriptions?package=$pkg"
        }
    }

    override fun disconnect() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { billingClient?.endConnection() }
        billingClient = null
    }
}
