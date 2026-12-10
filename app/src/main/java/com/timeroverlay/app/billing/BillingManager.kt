package com.timeroverlay.app.billing

import android.app.Activity
import android.content.Context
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
import com.timeroverlay.app.data.TimerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BillingUiState(
    val isConnected: Boolean = false,
    val formattedPrice: String = "$1.00",
    val isPurchaseInProgress: Boolean = false,
    val statusMessage: String? = null
)

class BillingManager(
    context: Context,
    private val repository: TimerRepository,
    private val scope: CoroutineScope
) : PurchasesUpdatedListener {

    private val _uiState = MutableStateFlow(BillingUiState())
    val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

    @Volatile
    private var proProductDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryProductDetails()
            queryExistingPurchases(userInitiated = false)
            return
        }

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                when (billingResult.responseCode) {
                    BillingClient.BillingResponseCode.OK -> {
                        _uiState.value = _uiState.value.copy(isConnected = true)
                        queryProductDetails()
                        queryExistingPurchases(userInitiated = false)
                    }
                    BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> {
                        // Billing 9.0.0: do NOT retry in a loop when Play Store is blocked/unavailable.
                        _uiState.value = _uiState.value.copy(
                            isConnected = false,
                            isPurchaseInProgress = false
                        )
                    }
                    else -> {
                        _uiState.value = _uiState.value.copy(
                            isConnected = false,
                            isPurchaseInProgress = false
                        )
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                _uiState.value = _uiState.value.copy(isConnected = false)
            }
        })
    }

    fun launchPurchaseFlow(activity: Activity) {
        if (!billingClient.isReady) {
            _uiState.value = _uiState.value.copy(
                statusMessage = "Google Play Billing is not ready. Please try again."
            )
            startConnection()
            return
        }

        val details = proProductDetails
        if (details == null) {
            _uiState.value = _uiState.value.copy(
                statusMessage = "Product details unavailable. Check your Play Store connection."
            )
            queryProductDetails()
            return
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        _uiState.value = _uiState.value.copy(isPurchaseInProgress = true, statusMessage = null)
        val result = billingClient.launchBillingFlow(activity, billingFlowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _uiState.value = _uiState.value.copy(
                isPurchaseInProgress = false,
                statusMessage = "Unable to start checkout (${result.debugMessage.ifBlank { result.responseCode.toString() }})."
            )
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            _uiState.value = _uiState.value.copy(
                statusMessage = "Connecting to Google Play..."
            )
            startConnection()
            return
        }
        queryExistingPurchases(userInitiated = true)
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?
    ) {
        _uiState.value = _uiState.value.copy(isPurchaseInProgress = false)
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { handlePurchase(it) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                // Silent dismiss
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryExistingPurchases(userInitiated = true)
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> {
                _uiState.value = _uiState.value.copy(
                    statusMessage = "Google Play Billing is unavailable on this device."
                )
            }
            else -> {
                _uiState.value = _uiState.value.copy(
                    statusMessage = "Purchase failed. Please try again."
                )
            }
        }
    }

    private fun queryProductDetails() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID_PRO_UNLIMITED)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = queryProductDetailsResult.productDetailsList
                    .firstOrNull { it.productId == PRODUCT_ID_PRO_UNLIMITED }
                proProductDetails = details
                val price = details?.oneTimePurchaseOfferDetails?.formattedPrice
                if (!price.isNullOrBlank()) {
                    _uiState.value = _uiState.value.copy(formattedPrice = price)
                }
            }
        }
    }

    private fun queryExistingPurchases(userInitiated: Boolean) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                if (userInitiated) {
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "Could not verify purchases with Google Play."
                    )
                }
                return@queryPurchasesAsync
            }

            val proPurchase = purchases.firstOrNull { purchase ->
                purchase.products.contains(PRODUCT_ID_PRO_UNLIMITED) &&
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED
            }

            if (proPurchase != null) {
                handlePurchase(proPurchase)
                if (userInitiated) {
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "Pro Unlimited Timers restored!"
                    )
                }
            } else if (userInitiated) {
                _uiState.value = _uiState.value.copy(
                    statusMessage = "No previous Pro purchase found for this Google account."
                )
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (!purchase.products.contains(PRODUCT_ID_PRO_UNLIMITED)) return

        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                scope.launch(Dispatchers.IO) {
                    repository.setProUnlocked(true)
                }
                if (!purchase.isAcknowledged) {
                    val ackParams = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(purchase.purchaseToken)
                        .build()
                    billingClient.acknowledgePurchase(ackParams) { ackResult ->
                        if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            _uiState.value = _uiState.value.copy(
                                statusMessage = "Pro unlocked! You can now add unlimited app timers."
                            )
                        }
                    }
                }
            }
            Purchase.PurchaseState.PENDING -> {
                _uiState.value = _uiState.value.copy(
                    statusMessage = "Purchase pending. Pro will unlock automatically once payment completes."
                )
            }
        }
    }

    companion object {
        const val PRODUCT_ID_PRO_UNLIMITED = "pro_unlimited_timers"
    }
}
