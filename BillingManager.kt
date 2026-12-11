package com.fabricadasextensoes.socialscheduler

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.*

class BillingManager(
    context: Context,
    private val onStatusChanged: (Boolean) -> Unit = {}
) : PurchasesUpdatedListener {

    companion object {
        // Use EXATAMENTE este ID ao criar a assinatura no Google Play Console
        const val SUBSCRIPTION_ID = "agendador_mensal"
        const val FREE_POST_LIMIT = 5
        private const val PREFS_NAME = "billing_prefs"
        private const val KEY_IS_PRO = "is_pro_subscriber"
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    private var subscriptionDetails: ProductDetails? = null

    fun isPro(): Boolean = prefs.getBoolean(KEY_IS_PRO, false)

    private fun saveProStatus(isPro: Boolean) {
        prefs.edit().putBoolean(KEY_IS_PRO, isPro).apply()
        onStatusChanged(isPro)
    }

    fun startConnection() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    querySubscriptionDetails()
                    checkActiveSubscription()
                }
            }

            override fun onBillingServiceDisconnected() {
                // O enableAutoServiceReconnection() reconecta automaticamente
            }
        })
    }

    private fun querySubscriptionDetails() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(SUBSCRIPTION_ID)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, result ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                subscriptionDetails = result.productDetailsList.firstOrNull()
            }
        }
    }

    private fun getSelectedOffer(details: ProductDetails): ProductDetails.SubscriptionOfferDetails? {
        val offers = details.subscriptionOfferDetails ?: return null
        // Prioriza a oferta com Teste Grátis (Free Trial) se a conta ainda tiver direito
        val trialOffer = offers.firstOrNull { offer ->
            offer.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L }
        }
        return trialOffer ?: offers.firstOrNull()
    }

    fun hasFreeTrial(): Boolean {
        val details = subscriptionDetails ?: return false
        val offer = getSelectedOffer(details) ?: return false
        return offer.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L }
    }

    fun getMonthlyPriceText(): String? {
        val details = subscriptionDetails ?: return null
        val offer = getSelectedOffer(details) ?: return null
        val paidPhase = offer.pricingPhases.pricingPhaseList.lastOrNull { it.priceAmountMicros > 0L }
        return paidPhase?.formattedPrice
    }

    fun launchSubscription(activity: Activity): Boolean {
        val details = subscriptionDetails ?: return false
        val offer = getSelectedOffer(details) ?: return false

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offer.offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        billingClient.launchBillingFlow(activity, flowParams)
        return true
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: List<Purchase>?
    ) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                handlePurchase(purchase)
            }
        }
    }

    fun checkActiveSubscription() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val activeSub = purchases.firstOrNull { purchase ->
                    purchase.products.contains(SUBSCRIPTION_ID) &&
                        purchase.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                if (activeSub != null) {
                    handlePurchase(activeSub)
                } else {
                    // Assinatura expirada ou não ativa: volta ao limite gratuito de 5 posts
                    saveProStatus(false)
                }
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (!purchase.products.contains(SUBSCRIPTION_ID)) return

        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            if (!purchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()

                billingClient.acknowledgePurchase(ackParams) { ackResult ->
                    if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        saveProStatus(true)
                    }
                }
            } else {
                saveProStatus(true)
            }
        }
    }

    fun endConnection() {
        billingClient.endConnection()
    }
}
