package com.example.billing

import android.app.Activity
import android.content.Context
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
import com.example.BuildConfig
import com.example.data.Entitlement
import com.example.data.ProTier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "PlayBillingRepo"

data class BillingUiSnapshot(
    val billingConnected: Boolean = false,
    val activeTier: ProTier = ProTier.FREE,
    val acknowledgedPurchaseTokens: List<String> = emptyList(),
    val formattedPricesByProductId: Map<String, String> = emptyMap(),
    val statusMessage: String = "Google Play Billing ready",
    val isDebugPreviewOverride: Boolean = false
)

/**
 * Pure policy helper used by both runtime billing resolution and unit tests.
 * Debug entitlement overrides are strictly ignored when isDebugBuild == false.
 */
object EntitlementGatePolicy {
    fun resolveEffectiveTier(
        serverEntitlements: List<Entitlement>,
        acknowledgedPlayProductIds: Set<String>,
        debugPreviewTierName: String,
        isDebugBuild: Boolean
    ): ProTier {
        val activeServer = serverEntitlements.firstOrNull { it.active }
        if (activeServer != null) {
            return when (activeServer.tier.uppercase()) {
                "STUDIO_TEAM", ProTier.STUDIO_TEAM.productId.uppercase() -> ProTier.STUDIO_TEAM
                "CREATOR_PRO", ProTier.CREATOR_PRO.productId.uppercase() -> ProTier.CREATOR_PRO
                else -> ProTier.FREE
            }
        }
        if (acknowledgedPlayProductIds.contains(ProTier.STUDIO_TEAM.productId)) {
            return ProTier.STUDIO_TEAM
        }
        if (acknowledgedPlayProductIds.contains(ProTier.CREATOR_PRO.productId)) {
            return ProTier.CREATOR_PRO
        }
        if (isDebugBuild) {
            return when (debugPreviewTierName.uppercase()) {
                "STUDIO_TEAM" -> ProTier.STUDIO_TEAM
                "CREATOR_PRO" -> ProTier.CREATOR_PRO
                else -> ProTier.FREE
            }
        }
        return ProTier.FREE
    }
}

class PlayBillingRepository(context: Context) : PurchasesUpdatedListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = context.applicationContext

    private val _snapshot = MutableStateFlow(BillingUiSnapshot())
    val snapshot: StateFlow<BillingUiSnapshot> = _snapshot.asStateFlow()

    private val productDetailsMap = mutableMapOf<String, ProductDetails>()
    private val acknowledgedProducts = mutableSetOf<String>()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryCatalogAndRestorePurchases()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _snapshot.value = _snapshot.value.copy(
                        billingConnected = true,
                        statusMessage = "Connected to Google Play Billing"
                    )
                    queryCatalogAndRestorePurchases()
                } else {
                    _snapshot.value = _snapshot.value.copy(
                        billingConnected = false,
                        statusMessage = "Play Billing unavailable (${billingResult.debugMessage.ifBlank { "code ${billingResult.responseCode}" }})"
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _snapshot.value = _snapshot.value.copy(
                    billingConnected = false,
                    statusMessage = "Play Billing service disconnected"
                )
            }
        })
    }

    fun queryCatalogAndRestorePurchases() {
        if (!billingClient.isReady) {
            startConnection()
            return
        }
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(ProTier.CREATOR_PRO.productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(ProTier.STUDIO_TEAM.productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val priceMap = mutableMapOf<String, String>()
                detailsResult.productDetailsList.forEach { details ->
                    productDetailsMap[details.productId] = details
                    val offer = details.subscriptionOfferDetails?.firstOrNull()
                    val formatted = offer?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
                    if (!formatted.isNullOrBlank()) {
                        priceMap[details.productId] = formatted
                    }
                }
                _snapshot.value = _snapshot.value.copy(
                    formattedPricesByProductId = priceMap,
                    statusMessage = if (priceMap.isEmpty()) {
                        "Play Console SKUs pending store publish; real-fiat reference prices shown."
                    } else {
                        "Play Billing catalog synced (${priceMap.size} tiers)."
                    }
                )
            } else {
                Log.w(TAG, "queryProductDetailsAsync failed: ${result.debugMessage}")
            }
        }

        restorePurchases()
    }

    fun restorePurchases() {
        if (!billingClient.isReady) return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                scope.launch { processPurchases(purchases) }
            }
        }
    }

    fun launchSubscriptionFlow(activity: Activity, tier: ProTier): String? {
        if (tier == ProTier.FREE) return null
        if (!billingClient.isReady) {
            startConnection()
            return "Google Play Billing is not connected on this device yet."
        }
        val details = productDetailsMap[tier.productId]
            ?: return "SKU '${tier.productId}' is not yet published in Play Console for this package."
        val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: return "No active subscription offer token returned for ${tier.productId}."

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .setOfferToken(offerToken)
                        .build()
                )
            )
            .build()
        val result = billingClient.launchBillingFlow(activity, flowParams)
        return if (result.responseCode == BillingClient.BillingResponseCode.OK) null
        else "Billing flow returned code ${result.responseCode}: ${result.debugMessage}"
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    scope.launch { processPurchases(purchases) }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _snapshot.value = _snapshot.value.copy(statusMessage = "Purchase cancelled by user.")
            }
            else -> {
                _snapshot.value = _snapshot.value.copy(
                    statusMessage = "Billing update error ${billingResult.responseCode}: ${billingResult.debugMessage}"
                )
            }
        }
    }

    private fun processPurchases(purchases: List<Purchase>) {
        val tokens = mutableListOf<String>()
        for (purchase in purchases) {
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                tokens += purchase.purchaseToken
                acknowledgedProducts.addAll(purchase.products)
                if (!purchase.isAcknowledged) {
                    val ackParams = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(purchase.purchaseToken)
                        .build()
                    billingClient.acknowledgePurchase(ackParams) { ackResult ->
                        if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            Log.i(TAG, "Acknowledged Play purchase ${purchase.products}")
                        } else {
                            Log.e(TAG, "Failed to acknowledge purchase: ${ackResult.debugMessage}")
                        }
                    }
                }
            }
        }
        val resolved = EntitlementGatePolicy.resolveEffectiveTier(
            serverEntitlements = emptyList(),
            acknowledgedPlayProductIds = acknowledgedProducts,
            debugPreviewTierName = "FREE",
            isDebugBuild = BuildConfig.DEBUG
        )
        _snapshot.value = _snapshot.value.copy(
            activeTier = resolved,
            acknowledgedPurchaseTokens = tokens,
            statusMessage = if (tokens.isNotEmpty()) "Restored ${tokens.size} Play purchase(s)." else _snapshot.value.statusMessage
        )
    }

    fun endConnection() {
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }
}
