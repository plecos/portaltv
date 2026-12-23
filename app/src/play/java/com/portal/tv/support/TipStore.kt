package com.portal.tv.support

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.portal.tv.R
import com.portal.tv.text.str
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Tips through Google Play's billing, in the Google Play build. Google Play shows its own payment sheet and handles the money;
 * Portal only learns that a tip was paid, and its order number. Each tip is consumed as soon as it is paid (that also
 * acknowledges it, so Google Play doesn't refund it), so it can be given again.
 *
 * Make one per screen that offers tips, and [close] it when the screen goes.
 */
class TipStore(context: Context) {

    val available = true

    private var flow: CompletableDeferred<Pair<BillingResult, List<Purchase>?>>? = null
    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> flow?.complete(result to purchases) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()
    private val details = mutableMapOf<Tip, ProductDetails>()

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    /** Each tip's price, as Google Play shows it to this person (in their currency). Empty when Google Play can't be reached. */
    suspend fun prices(): Map<Tip, String> {
        if (!connect()) return emptyMap()
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            Tip.entries.map {
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(it.productId)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            }
        ).build()
        val list = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { result, found ->
                if (cont.isActive) cont.resume(
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) found.productDetailsList else emptyList()
                )
            }
        }
        val prices = mutableMapOf<Tip, String>()
        for (product in list) {
            val tip = Tip.forProduct(product.productId) ?: continue
            val offer = product.oneTimePurchaseOfferDetailsList?.firstOrNull() ?: continue
            details[tip] = product
            prices[tip] = offer.formattedPrice
        }
        return prices
    }

    /** Shows Google Play's payment sheet for [tip], and finishes the tip once it is paid. Call [prices] first. */
    suspend fun give(activity: Activity, tip: Tip): TipResult {
        val product = details[tip] ?: return TipResult.Failed(str(R.string.google_play_isnt_offering_tips_right_now))
        if (!connect()) return TipResult.Failed(str(R.string.couldnt_reach_google_play))
        val offer = product.oneTimePurchaseOfferDetailsList?.firstOrNull()
        val item = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product)
        offer?.offerToken?.let { item.setOfferToken(it) }
        val waiting = CompletableDeferred<Pair<BillingResult, List<Purchase>?>>()
        flow = waiting
        val launched = withContext(Dispatchers.Main) {
            client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item.build())).build())
        }
        if (launched.responseCode != BillingClient.BillingResponseCode.OK) {
            flow = null
            return failure(launched)
        }
        val (result, purchases) = waiting.await()
        flow = null
        return when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val purchase = purchases?.firstOrNull { tip.productId in it.products } ?: return TipResult.Failed(str(R.string.google_play_didnt_say))
                finish(purchase) ?: TipResult.Pending
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> TipResult.Cancelled
            // An earlier tip that was paid but not finished (Portal closed in between): finish it, and this one can go ahead next time.
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> finishWaiting().firstOrNull { it.tip == tip } ?: failure(result)
            else -> failure(result)
        }
    }

    /**
     * Finishes tips that were paid but not finished: a slow payment that has gone through since, or one paid just before Portal
     * closed. Returns them, so each can be thanked (and a listed one asked for a name).
     */
    suspend fun finishWaiting(): List<TipResult.Given> {
        if (!connect()) return emptyList()
        val purchases = suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
            ) { result, found ->
                if (cont.isActive) cont.resume(if (result.responseCode == BillingClient.BillingResponseCode.OK) found else emptyList())
            }
        }
        return purchases.mapNotNull { finish(it) }
    }

    /** Consumes a paid tip. Null while it is still waiting to be paid, or if it couldn't be finished (it is tried again later). */
    private suspend fun finish(purchase: Purchase): TipResult.Given? {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return null
        val tip = purchase.products.firstNotNullOfOrNull { Tip.forProduct(it) } ?: return null
        val consumed = suspendCancellableCoroutine { cont ->
            client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { result, _ ->
                if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
            }
        }
        if (!consumed) {
            Log.w("Portal", "tips: couldn't finish a paid tip; it is tried again next time")
            return null
        }
        return TipResult.Given(tip, purchase.orderId ?: purchase.purchaseToken.take(24))
    }

    private fun failure(result: BillingResult): TipResult.Failed = TipResult.Failed(
        when (result.responseCode) {
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_DISCONNECTED -> str(R.string.couldnt_reach_google_play)
            BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> str(R.string.google_play_isnt_offering_tips_right_now)
            else -> str(R.string.google_play_couldnt_take_tip)
        }
    )

    fun close() {
        flow?.cancel()
        client.endConnection()
    }
}
