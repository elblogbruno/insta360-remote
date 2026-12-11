package dev.i360remote.mobile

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ProBillingState(
    val isPro: Boolean = false,
    val formattedPrice: String = "4,99 €",
    val billingReady: Boolean = false,
    val statusMessage: String? = null,
)

/**
 * Google Play Billing v8 manager for the one-time non-consumable unlock "instaremote_pro".
 * - Automatically queries existing purchases on startup and on Restore.
 * - Acknowledges purchases immediately (required by Play Billing policy).
 * - Persists unlocked entitlement locally for offline outdoor rides.
 */
class ProBillingManager(private val context: Context) : PurchasesUpdatedListener {
    companion object {
        const val PRODUCT_ID = "instaremote_pro"
        private const val PREFS_NAME = "instaremote_pro_prefs"
        private const val KEY_IS_PRO = "is_pro_unlocked"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        ProBillingState(isPro = prefs.getBoolean(KEY_IS_PRO, false)),
    )
    val state: StateFlow<ProBillingState> = _state.asStateFlow()

    private var productDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
        )
        .enableAutoServiceReconnection()
        .build()

    fun start() {
        if (billingClient.isReady) {
            queryProductAndPurchases()
            return
        }
        billingClient.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        _state.value = _state.value.copy(billingReady = true)
                        queryProductAndPurchases()
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _state.value = _state.value.copy(billingReady = false)
                }
            },
        )
    }

    fun end() {
        if (billingClient.isReady) billingClient.endConnection()
    }

    private fun queryProductAndPurchases() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID)
                .setProductType(BillingClient.ProductType.INAPP)
                .build(),
        )
        val params = QueryProductDetailsParams.newBuilder().setProductList(productList).build()
        billingClient.queryProductDetailsAsync(params) { result, detailsResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val d = detailsResult.productDetailsList.firstOrNull { it.productId == PRODUCT_ID }
                productDetails = d
                val price = d?.oneTimePurchaseOfferDetails?.formattedPrice
                if (!price.isNullOrBlank()) {
                    _state.value = _state.value.copy(formattedPrice = price)
                }
            }
        }
        restorePurchases(silent = true)
    }

    fun restorePurchases(silent: Boolean = false) {
        if (!billingClient.isReady) {
            if (!silent) {
                _state.value = _state.value.copy(statusMessage = "Google Play no disponible en este momento.")
            }
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val owned = purchases.any { p ->
                    p.products.contains(PRODUCT_ID) && p.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                purchases.forEach(::handlePurchase)
                if (owned) {
                    setProUnlocked(true)
                    if (!silent) _state.value = _state.value.copy(statusMessage = "Compra restaurada · InstaRemote Pro activo.")
                } else if (!silent) {
                    _state.value = _state.value.copy(statusMessage = "No se encontró ninguna compra previa en esta cuenta.")
                }
            }
        }
    }

    fun launchPurchase(activity: Activity) {
        val details = productDetails
        if (!billingClient.isReady || details == null) {
            _state.value = _state.value.copy(
                statusMessage = "Producto '$PRODUCT_ID' pendiente de activar en Google Play Console.",
            )
            return
        }
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build(),
                ),
            )
            .build()
        billingClient.launchBillingFlow(activity, flowParams)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach(::handlePurchase)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.value = _state.value.copy(statusMessage = null)
            }
            else -> {
                _state.value = _state.value.copy(statusMessage = "Error de compra (${result.responseCode}).")
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (!purchase.products.contains(PRODUCT_ID)) return
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            setProUnlocked(true)
            if (!purchase.isAcknowledged) {
                val ack = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                billingClient.acknowledgePurchase(ack) { }
            }
        }
    }

    private fun setProUnlocked(unlocked: Boolean) {
        prefs.edit().putBoolean(KEY_IS_PRO, unlocked).apply()
        _state.value = _state.value.copy(isPro = unlocked, statusMessage = null)
    }
}
