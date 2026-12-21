package com.antiscroller.kitty.billing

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
import com.antiscroller.kitty.auth.GoogleAuthManager
import com.antiscroller.kitty.data.ScrollDataManager

/**
 * Manages Google Play In-App Billing for Clawse:
 * 1. Cosmetic Pack ($2.50 One-Time Lifetime): Unlocks every premium cat breed, including future ones.
 * 2. Guardian Parental Control ($3.00/mo or $30.00/yr Subscription): Real-time tamper alerts & heartbeat.
 * Supports UPI (Google Pay, PhonePe, Paytm) and Cards out-of-the-box via Google Play Checkout.
 */
class BillingManager(
    private val context: Context,
    private val onPurchaseResultListener: ((Boolean, String) -> Unit)? = null
) : PurchasesUpdatedListener {

    companion object {
        private const val TAG = "BillingManager"

        const val PRODUCT_COSMETIC_PACK = "clawback_cosmetic_pack"
        const val PRODUCT_PARENTAL_MONTHLY = "clawback_parental_monthly"
        const val PRODUCT_PARENTAL_UNLIMITED = "clawback_parental_unlimited"

        // Billing periods for the Guardian subscription's base plans (ISO 8601 durations
        // reported by Play Billing). Both plans live under the one product id above -
        // add the yearly base plan to that existing subscription in Play Console, Play
        // Billing exposes it here automatically, no new product id needed.
        const val PERIOD_MONTHLY = "P1M"
        const val PERIOD_ANNUAL = "P1Y"
    }

    private val dataManager: ScrollDataManager = ScrollDataManager.getInstance(context)

    private val pendingPurchasesParams = PendingPurchasesParams.newBuilder()
        .enableOneTimeProducts()
        .build()

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(pendingPurchasesParams)
        .build()

    private var cosmeticProductDetails: ProductDetails? = null
    private var parentalProductDetails: ProductDetails? = null
    private var unlimitedProductDetails: ProductDetails? = null

    private var isConnected = false

    /** Invoked on Play Billing callback threads whenever product details finish loading. */
    var onProductDetailsUpdated: (() -> Unit)? = null

    init {
        startConnection()
    }

    fun startConnection(onConnected: (() -> Unit)? = null) {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    isConnected = true
                    Log.i(TAG, "Google Play Billing client connected successfully.")
                    queryProducts()
                    queryActivePurchases()
                    onConnected?.invoke()
                } else {
                    Log.w(TAG, "Billing setup failed with code: ${billingResult.responseCode} - ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                isConnected = false
                Log.w(TAG, "Billing service disconnected. Will reconnect on next user action.")
            }
        })
    }

    fun queryProducts() {
        if (!billingClient.isReady) return

        // Query In-App One-Time (Cosmetics)
        val inAppProductList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_COSMETIC_PACK)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val inAppParams = QueryProductDetailsParams.newBuilder()
            .setProductList(inAppProductList)
            .build()

        billingClient.queryProductDetailsAsync(inAppParams) { billingResult, productDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                for (details in productDetailsResult.productDetailsList) {
                    if (details.productId == PRODUCT_COSMETIC_PACK) {
                        cosmeticProductDetails = details
                        Log.i(TAG, "Loaded cosmetic details: ${details.name} - ${getCosmeticFormattedPrice()}")
                        onProductDetailsUpdated?.invoke()
                    }
                }
            }
        }

        // Query Subscriptions (Parental Single + Unlimited)
        val subsProductList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_PARENTAL_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_PARENTAL_UNLIMITED)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val subsParams = QueryProductDetailsParams.newBuilder()
            .setProductList(subsProductList)
            .build()

        billingClient.queryProductDetailsAsync(subsParams) { billingResult, productDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                for (details in productDetailsResult.productDetailsList) {
                    if (details.productId == PRODUCT_PARENTAL_MONTHLY) {
                        parentalProductDetails = details
                        Log.i(TAG, "Loaded parental sub details: ${details.name} - ${getParentalFormattedPrice()}")
                        onProductDetailsUpdated?.invoke()
                    } else if (details.productId == PRODUCT_PARENTAL_UNLIMITED) {
                        unlimitedProductDetails = details
                        Log.i(TAG, "Loaded unlimited sub details: ${details.name} - ${getParentalUnlimitedFormattedPrice()}")
                        onProductDetailsUpdated?.invoke()
                    }
                }
            }
        }
    }

    /** Triggers a connection/product query if any SKU details are not yet loaded. */
    fun ensureProductsLoaded() {
        if (cosmeticProductDetails != null && parentalProductDetails != null) return
        if (!billingClient.isReady) {
            startConnection()
        } else {
            queryProducts()
        }
    }

    fun getCosmeticFormattedPrice(): String? {
        return cosmeticProductDetails?.oneTimePurchaseOfferDetails?.formattedPrice
    }

    /** The offer whose recurring (last) pricing phase matches the requested billing period. */
    private fun findParentalOffer(period: String): ProductDetails.SubscriptionOfferDetails? {
        return parentalProductDetails?.subscriptionOfferDetails?.firstOrNull { offer ->
            offer.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod == period
        }
    }

    /** True if the offer for this period starts with a $0 introductory (free trial) phase. */
    fun hasParentalFreeTrial(period: String = PERIOD_MONTHLY): Boolean {
        val phases = findParentalOffer(period)?.pricingPhases?.pricingPhaseList ?: return false
        return phases.size > 1 && phases.first().priceAmountMicros == 0L
    }

    fun getParentalFormattedPrice(period: String = PERIOD_MONTHLY): String? {
        val offer = findParentalOffer(period)
        val recurringPhase = offer?.pricingPhases?.pricingPhaseList?.lastOrNull()
        val suffix = if (period == PERIOD_ANNUAL) "/ yr" else "/ mo"
        return recurringPhase?.formattedPrice?.let { "$it $suffix" }
    }

    fun getParentalUnlimitedFormattedPrice(period: String = PERIOD_MONTHLY): String? {
        val offer = unlimitedProductDetails?.subscriptionOfferDetails?.firstOrNull { o ->
            o.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod == period
        } ?: unlimitedProductDetails?.subscriptionOfferDetails?.firstOrNull()
        val recurringPhase = offer?.pricingPhases?.pricingPhaseList?.lastOrNull()
        val suffix = if (recurringPhase?.billingPeriod == PERIOD_ANNUAL) "/ yr" else "/ mo"
        return recurringPhase?.formattedPrice?.let { "$it $suffix" }
    }

    fun launchParentalUnlimitedPurchase(activity: Activity, period: String = PERIOD_MONTHLY): Boolean {
        val details = unlimitedProductDetails
        val offerToken = (details?.subscriptionOfferDetails?.firstOrNull { o ->
            o.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod == period
        } ?: details?.subscriptionOfferDetails?.firstOrNull())?.offerToken
        if (details == null || offerToken == null) {
            if (!billingClient.isReady) {
                startConnection { launchParentalUnlimitedPurchase(activity, period) }
            } else {
                queryProducts()
            }
            onPurchaseResultListener?.invoke(false, "Unlimited plan is not available in Play Store yet.")
            return false
        }
        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .setOfferToken(offerToken)
                .build()
        )
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()
        return billingClient.launchBillingFlow(activity, flowParams).responseCode == BillingClient.BillingResponseCode.OK
    }

    fun launchCosmeticPurchase(activity: Activity): Boolean {
        val details = cosmeticProductDetails
        if (details == null) {
            if (!billingClient.isReady) {
                startConnection { launchCosmeticPurchase(activity) }
            } else {
                queryProducts()
            }
            onPurchaseResultListener?.invoke(false, "Play Store product details still loading. Please try again.")
            return false
        }

        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .build()
        )

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val responseCode = billingClient.launchBillingFlow(activity, flowParams).responseCode
        return responseCode == BillingClient.BillingResponseCode.OK
    }

    fun launchParentalSubscriptionPurchase(activity: Activity, period: String = PERIOD_MONTHLY): Boolean {
        val details = parentalProductDetails
        val offerToken = findParentalOffer(period)?.offerToken
        if (details == null || offerToken == null) {
            if (!billingClient.isReady) {
                startConnection { launchParentalSubscriptionPurchase(activity, period) }
            } else {
                queryProducts()
            }
            onPurchaseResultListener?.invoke(false, "Play Store subscription details still loading. Please try again.")
            return false
        }

        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .setOfferToken(offerToken)
                .build()
        )

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val responseCode = billingClient.launchBillingFlow(activity, flowParams).responseCode
        return responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases != null) {
                    for (purchase in purchases) {
                        handlePurchase(purchase)
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Log.d(TAG, "User cancelled the purchase.")
                onPurchaseResultListener?.invoke(false, "Purchase cancelled.")
            }
            else -> {
                Log.e(TAG, "Purchase failed: ${billingResult.responseCode} - ${billingResult.debugMessage}")
                onPurchaseResultListener?.invoke(false, "Purchase failed: ${billingResult.debugMessage}")
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            return
        }

        var unlockedCosmetic = false
        var subscribedParental = false

        if (purchase.products.contains(PRODUCT_COSMETIC_PACK)) {
            dataManager.isCosmeticPackUnlocked = true
            unlockedCosmetic = true
            Log.i(TAG, "Cosmetic Pack unlocked successfully!")
        }

        if (purchase.products.contains(PRODUCT_PARENTAL_MONTHLY)) {
            dataManager.isParentalSubscribed = true
            subscribedParental = true
            Log.i(TAG, "Parental Control subscription activated!")
        }

        if (purchase.products.contains(PRODUCT_PARENTAL_UNLIMITED)) {
            dataManager.isParentalSubscribed = true
            dataManager.isParentalUnlimited = true
            subscribedParental = true
            Log.i(TAG, "Parental Control Unlimited subscription activated!")
        }

        GoogleAuthManager.syncEntitlementsToAccount(context)

        if (!purchase.isAcknowledged) {
            val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()

            billingClient.acknowledgePurchase(acknowledgePurchaseParams) { billingResult ->
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.i(TAG, "Purchase acknowledged successfully.")
                } else {
                    Log.w(TAG, "Failed to acknowledge purchase: ${billingResult.debugMessage}")
                }
            }
        }

        val msg = when {
            unlockedCosmetic && subscribedParental -> "All Kitties & Parental Control unlocked!"
            unlockedCosmetic -> "All premium cats unlocked!"
            subscribedParental -> "Guardian Parental Alerts activated!"
            else -> "Purchase successful!"
        }
        onPurchaseResultListener?.invoke(true, msg)
    }

    fun restorePurchases(onComplete: (Boolean, String) -> Unit) {
        if (!billingClient.isReady) {
            startConnection { restorePurchases(onComplete) }
            return
        }

        var restoredCount = 0

        // Query In-App
        val inAppParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(inAppParams) { inAppResult, inAppPurchases ->
            if (inAppResult.responseCode == BillingClient.BillingResponseCode.OK) {
                for (purchase in inAppPurchases) {
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        if (purchase.products.contains(PRODUCT_COSMETIC_PACK)) {
                            dataManager.isCosmeticPackUnlocked = true
                            restoredCount++
                        }
                        if (!purchase.isAcknowledged) {
                            acknowledgeAsync(purchase)
                        }
                    }
                }
            }

            // Query Subscriptions
            val subsParams = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()

            billingClient.queryPurchasesAsync(subsParams) { subsResult, subsPurchases ->
                if (subsResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    for (purchase in subsPurchases) {
                        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                            if (purchase.products.contains(PRODUCT_PARENTAL_MONTHLY)) {
                                dataManager.isParentalSubscribed = true
                                restoredCount++
                            }
                            if (purchase.products.contains(PRODUCT_PARENTAL_UNLIMITED)) {
                                dataManager.isParentalSubscribed = true
                                dataManager.isParentalUnlimited = true
                                restoredCount++
                            }
                            if (!purchase.isAcknowledged) {
                                acknowledgeAsync(purchase)
                            }
                        }
                    }
                }

                if (restoredCount > 0) {
                    GoogleAuthManager.syncEntitlementsToAccount(context)
                    onComplete(true, "Successfully restored $restoredCount purchases!")
                } else {
                    onComplete(false, "No active purchases found for this Google account.")
                }
            }
        }
    }

    fun queryActivePurchases() {
        if (!billingClient.isReady) return

        val inAppParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        // Mirror Play's owned set both ways, so refunds and lapsed subscriptions revoke access (only on a successful query)
        billingClient.queryPurchasesAsync(inAppParams) { res, purchases ->
            if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                dataManager.isCosmeticPackUnlocked = purchases.any {
                    it.purchaseState == Purchase.PurchaseState.PURCHASED && it.products.contains(PRODUCT_COSMETIC_PACK)
                }
                if (dataManager.isCosmeticPackUnlocked) {
                    GoogleAuthManager.syncEntitlementsToAccount(context)
                }
            }
        }

        val subsParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(subsParams) { res, purchases ->
            if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                val hasUnlimited = purchases.any {
                    it.purchaseState == Purchase.PurchaseState.PURCHASED && it.products.contains(PRODUCT_PARENTAL_UNLIMITED)
                }
                val hasMonthly = purchases.any {
                    it.purchaseState == Purchase.PurchaseState.PURCHASED && it.products.contains(PRODUCT_PARENTAL_MONTHLY)
                }
                dataManager.isParentalUnlimited = hasUnlimited
                dataManager.isParentalSubscribed = hasMonthly || hasUnlimited
                if (dataManager.hasPaidParentalSubscription) {
                    GoogleAuthManager.syncEntitlementsToAccount(context)
                }
            }
        }
    }

    private fun acknowledgeAsync(purchase: Purchase) {
        val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(acknowledgePurchaseParams) { }
    }

    fun endConnection() {
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }
}
