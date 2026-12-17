package com.example.monetization

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.example.data.preferences.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BillingConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    UNAVAILABLE
}

data class MonthlyPlanUiItem(
    val spec: SubscriptionPlanSpec,
    val formattedPrice: String?,
    val billingPeriodText: String,
    val offerToken: String?,
    val isPlayStoreSkuReady: Boolean,
    val isCurrentActivePlan: Boolean
)

data class BillingUiState(
    val connectionStatus: BillingConnectionStatus = BillingConnectionStatus.DISCONNECTED,
    val isProActive: Boolean = false,
    val activeProductId: String = "",
    val plans: List<MonthlyPlanUiItem> = MonetizationCatalog.monthlyPlans.map {
        MonthlyPlanUiItem(
            spec = it,
            formattedPrice = null,
            billingPeriodText = "Monthly",
            offerToken = null,
            isPlayStoreSkuReady = false,
            isCurrentActivePlan = false
        )
    },
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val diagnosticNote: String? = null
)

class BillingManager(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val onProEntitlementChanged: (Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(BillingUiState())
    val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

    private val cachedProductDetails = mutableMapOf<String, ProductDetails>()

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases != null) {
                    scope.launch { processPurchases(purchases, notifyNewPurchase = true) }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _uiState.update { it.copy(isBusy = false, statusMessage = "Subscription checkout canceled.") }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                scope.launch { refreshActiveSubscriptions(notifyIfRestored = true) }
            }
            else -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Play Billing: ${billingResult.debugMessage.ifBlank { "Code ${billingResult.responseCode}" }}"
                    )
                }
            }
        }
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun connectAndSync() {
        if (billingClient.isReady) {
            scope.launch {
                queryMonthlyProducts()
                refreshActiveSubscriptions(notifyIfRestored = false)
            }
            return
        }
        _uiState.update { it.copy(connectionStatus = BillingConnectionStatus.CONNECTING) }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _uiState.update {
                        it.copy(
                            connectionStatus = BillingConnectionStatus.CONNECTED,
                            diagnosticNote = null
                        )
                    }
                    scope.launch {
                        queryMonthlyProducts()
                        refreshActiveSubscriptions(notifyIfRestored = false)
                    }
                } else {
                    Log.w(TAG, "Billing setup failed (${billingResult.responseCode}): ${billingResult.debugMessage}")
                    _uiState.update {
                        it.copy(
                            connectionStatus = BillingConnectionStatus.UNAVAILABLE,
                            diagnosticNote = "Google Play Billing unavailable (${billingResult.debugMessage.ifBlank { "Play Store not signed in or sideloaded build" }})."
                        )
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                // Automatic reconnection is enabled via enableAutoServiceReconnection()
                _uiState.update { it.copy(connectionStatus = BillingConnectionStatus.DISCONNECTED) }
            }
        })
    }

    suspend fun queryMonthlyProducts() {
        val productList = MonetizationCatalog.allSubscriptionProductIds.map { sku ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(sku)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        val result = withContext(Dispatchers.IO) {
            billingClient.queryProductDetails(params)
        }
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            _uiState.update {
                it.copy(
                    diagnosticNote = "Could not load Play Store plans: ${result.billingResult.debugMessage}"
                )
            }
            return
        }

        val detailsList = result.productDetailsList.orEmpty()
        cachedProductDetails.clear()
        detailsList.forEach { pd -> cachedProductDetails[pd.productId] = pd }

        val activeId = _uiState.value.activeProductId
        val updatedPlans = MonetizationCatalog.monthlyPlans.map { spec ->
            val details = cachedProductDetails[spec.productId]
            val firstOffer = details?.subscriptionOfferDetails?.firstOrNull()
            val pricingPhase = firstOffer?.pricingPhases?.pricingPhaseList?.lastOrNull()
                ?: firstOffer?.pricingPhases?.pricingPhaseList?.firstOrNull()
            MonthlyPlanUiItem(
                spec = spec,
                formattedPrice = pricingPhase?.formattedPrice,
                billingPeriodText = formatBillingPeriod(pricingPhase?.billingPeriod),
                offerToken = firstOffer?.offerToken,
                isPlayStoreSkuReady = details != null && firstOffer != null,
                isCurrentActivePlan = activeId == spec.productId
            )
        }

        val missingSkus = updatedPlans.none { it.isPlayStoreSkuReady }
        _uiState.update {
            it.copy(
                plans = updatedPlans,
                diagnosticNote = if (missingSkus) {
                    "Play Billing connected. Create subscription SKUs (${MonetizationCatalog.allSubscriptionProductIds.joinToString(", ")}) in Google Play Console to show live regional pricing and enable checkout."
                } else {
                    null
                }
            )
        }
    }

    suspend fun refreshActiveSubscriptions(notifyIfRestored: Boolean) {
        if (!billingClient.isReady) return
        _uiState.update { it.copy(isBusy = true) }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        val purchasesResult = withContext(Dispatchers.IO) {
            billingClient.queryPurchasesAsync(params)
        }

        if (purchasesResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            processPurchases(purchasesResult.purchasesList, notifyNewPurchase = notifyIfRestored)
        } else {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = if (notifyIfRestored) {
                        "Could not query Play subscriptions (${purchasesResult.billingResult.debugMessage})."
                    } else it.statusMessage
                )
            }
        }
    }

    private suspend fun processPurchases(purchases: List<Purchase>, notifyNewPurchase: Boolean) {
        val validPurchase = purchases.firstOrNull { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                purchase.products.any { it in MonetizationCatalog.allSubscriptionProductIds }
        }

        val pendingPurchase = purchases.firstOrNull {
            it.purchaseState == Purchase.PurchaseState.PENDING
        }

        if (validPurchase != null) {
            if (!validPurchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(validPurchase.purchaseToken)
                    .build()
                val ackResult = withContext(Dispatchers.IO) {
                    billingClient.acknowledgePurchase(ackParams)
                }
                if (ackResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.w(TAG, "Acknowledge failed: ${ackResult.debugMessage}")
                }
            }

            val productId = validPurchase.products.firstOrNull().orEmpty()
            settingsRepository.updateSubscriptionEntitlement(
                isProActive = true,
                productId = productId,
                purchaseToken = validPurchase.purchaseToken
            )
            onProEntitlementChanged(true)
            _uiState.update { state ->
                state.copy(
                    isProActive = true,
                    activeProductId = productId,
                    isBusy = false,
                    plans = state.plans.map { it.copy(isCurrentActivePlan = it.spec.productId == productId) },
                    statusMessage = if (notifyNewPurchase) {
                        "StudioBoss Pro Monthly active — all ads removed!"
                    } else state.statusMessage
                )
            }
        } else {
            settingsRepository.updateSubscriptionEntitlement(
                isProActive = false,
                productId = "",
                purchaseToken = ""
            )
            onProEntitlementChanged(false)
            _uiState.update { state ->
                state.copy(
                    isProActive = false,
                    activeProductId = "",
                    isBusy = false,
                    plans = state.plans.map { it.copy(isCurrentActivePlan = false) },
                    statusMessage = when {
                        pendingPurchase != null -> "Your Google Play subscription payment is pending confirmation."
                        notifyNewPurchase -> "No active StudioBoss Pro subscription found on this Google Play account."
                        else -> state.statusMessage
                    }
                )
            }
        }
    }

    fun launchSubscriptionCheckout(activity: Activity?, productId: String) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            _uiState.update { it.copy(statusMessage = "Unable to launch checkout from inactive screen.") }
            return
        }
        if (!billingClient.isReady) {
            connectAndSync()
            _uiState.update {
                it.copy(
                    statusMessage = "Connecting to Google Play Billing. Ensure Play Store is installed and signed in."
                )
            }
            return
        }

        val productDetails = cachedProductDetails[productId]
        val offerToken = productDetails?.subscriptionOfferDetails?.firstOrNull()?.offerToken
        if (productDetails == null || offerToken.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    statusMessage = "Play Console SKU \"$productId\" is not published yet. Configure this monthly subscription in Google Play Console to process live payments."
                )
            }
            return
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .setOfferToken(offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _uiState.update {
                it.copy(statusMessage = "Checkout failed: ${result.debugMessage}")
            }
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            connectAndSync()
            return
        }
        scope.launch {
            refreshActiveSubscriptions(notifyIfRestored = true)
        }
    }

    fun openPlayStoreSubscriptionCenter(context: Context) {
        val activeSku = _uiState.value.activeProductId
        val url = if (activeSku.isNotBlank()) {
            "https://play.google.com/store/account/subscriptions?sku=$activeSku&package=${context.packageName}"
        } else {
            "https://play.google.com/store/account/subscriptions"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun destroy() {
        runCatching { billingClient.endConnection() }
    }

    private fun formatBillingPeriod(isoPeriod: String?): String = when (isoPeriod) {
        "P1W" -> "Weekly"
        "P1M" -> "Monthly"
        "P3M" -> "Quarterly"
        "P6M" -> "6 Months"
        "P1Y" -> "Yearly"
        else -> "Monthly"
    }

    companion object {
        private const val TAG = "BillingManager"
    }
}
