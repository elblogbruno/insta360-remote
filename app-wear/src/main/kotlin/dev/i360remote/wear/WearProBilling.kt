package dev.i360remote.wear

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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

data class WearProState(
    val isPro: Boolean = false,
    val formattedPrice: String = "4,99 €",
    val message: String? = null,
)

/**
 * Google Play Billing v8 for Wear OS sharing the exact same "instaremote_pro" product ID
 * as app-mobile so a single purchase unlocks both Phone and Watch automatically.
 */
class WearProBilling(context: Context) : PurchasesUpdatedListener {
    companion object {
        const val PRODUCT_ID = "instaremote_pro"
        private const val PREFS = "instaremote_pro_prefs"
        private const val KEY_PRO = "is_pro_unlocked"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(WearProState(isPro = prefs.getBoolean(KEY_PRO, false)))
    val state: StateFlow<WearProState> = _state.asStateFlow()

    private var productDetails: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun start() {
        if (client.isReady) {
            queryAll()
            return
        }
        client.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) queryAll()
                }
                override fun onBillingServiceDisconnected() {}
            },
        )
    }

    fun end() {
        if (client.isReady) client.endConnection()
    }

    private fun queryAll() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build(),
                ),
            )
            .build()
        client.queryProductDetailsAsync(params) { res, detailsResult ->
            if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                val d = detailsResult.productDetailsList.firstOrNull { it.productId == PRODUCT_ID }
                productDetails = d
                val price = d?.oneTimePurchaseOfferDetails?.formattedPrice
                if (!price.isNullOrBlank()) _state.value = _state.value.copy(formattedPrice = price)
            }
        }
        restore(silent = true)
    }

    fun restore(silent: Boolean = false) {
        if (!client.isReady) return
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { res, purchases ->
            if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                val owned = purchases.any { it.products.contains(PRODUCT_ID) && it.purchaseState == Purchase.PurchaseState.PURCHASED }
                purchases.forEach(::handlePurchase)
                if (owned) {
                    setUnlocked(true)
                    if (!silent) _state.value = _state.value.copy(message = "Pro restaurado ✓")
                } else if (!silent) {
                    _state.value = _state.value.copy(message = "Sin compra previa")
                }
            }
        }
    }

    fun launchPurchase(activity: Activity) {
        val d = productDetails
        if (!client.isReady || d == null) {
            _state.value = _state.value.copy(message = "Activa Pro en Play Store")
            return
        }
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()),
            )
            .build()
        client.launchBillingFlow(activity, flow)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
            purchases?.forEach(::handlePurchase)
        }
    }

    private fun handlePurchase(p: Purchase) {
        if (!p.products.contains(PRODUCT_ID)) return
        if (p.purchaseState == Purchase.PurchaseState.PURCHASED) {
            setUnlocked(true)
            if (!p.isAcknowledged) {
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
            }
        }
    }

    private fun setUnlocked(unlocked: Boolean) {
        prefs.edit().putBoolean(KEY_PRO, unlocked).apply()
        _state.value = _state.value.copy(isPro = unlocked, message = null)
    }
}

/** Differentiated wrist vibration alerts for recording start/stop and unexpected disconnects. */
object WearHaptics {
    private fun vib(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    fun recStarted(context: Context) {
        vib(context)?.vibrate(VibrationEffect.createOneShot(120L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun recStopped(context: Context) {
        vib(context)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 55L, 70L, 55L), -1))
    }

    fun disconnectAlert(context: Context) {
        vib(context)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 45L, 45L, 45L, 45L, 110L), -1))
    }
}
