package com.gos.cademeucelular.billing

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
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

data class SubscriptionBillingState(
    val isConnected: Boolean = false,
    val formattedPricesById: Map<String, String> = emptyMap(),
    val hasPendingPurchase: Boolean = false,
)

/**
 * Gerencia assinaturas anuais Google Play Billing (v9+) para o CadeMeuCelular
 * (`cmc_annual_4990` e `cmc_family_8990`), com suporte a oferta de 7 dias gratis e restauracao.
 */
class PlayBillingManager(
    context: Context,
    private val onSubscriptionReadyToVerify: (
        productId: String,
        orderId: String,
        purchaseToken: String,
        onVerified: () -> Unit,
        onFailed: () -> Unit,
    ) -> Unit,
    private val onStatusMessage: (String) -> Unit,
) {
    private val _state = MutableStateFlow(SubscriptionBillingState())
    val state: StateFlow<SubscriptionBillingState> = _state.asStateFlow()

    private val detailsCache = ConcurrentHashMap<String, ProductDetails>()
    private val inFlightTokens: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private var productIds: List<String> = listOf("cmc_annual_5000", "cmc_family_7000")

    private val purchasesUpdatedListener = PurchasesUpdatedListener { result, purchases ->
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty().forEach { handlePurchase(it) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                onStatusMessage("Assinatura cancelada pelo usuario.")
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                onStatusMessage("Restaurando assinatura ativa no Google Play...")
                queryActiveSubscriptions()
            }
            else -> {
                val msg = result.debugMessage.ifBlank { "codigo ${result.responseCode}" }
                onStatusMessage("Google Play nao concluiu a assinatura ($msg).")
            }
        }
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build(),
        )
        .enableAutoServiceReconnection()
        .build()

    fun connectAndQuery(ids: List<String>) {
        if (ids.isNotEmpty()) productIds = ids.distinct()
        if (billingClient.isReady) {
            querySubscriptionProducts(productIds)
            queryActiveSubscriptions()
            return
        }
        if (billingClient.connectionState == BillingClient.ConnectionState.CONNECTING) return
        billingClient.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        _state.value = _state.value.copy(isConnected = true)
                        querySubscriptionProducts(productIds)
                        queryActiveSubscriptions()
                    } else {
                        _state.value = _state.value.copy(isConnected = false)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _state.value = _state.value.copy(isConnected = false)
                }
            },
        )
    }

    fun restoreSubscriptions() {
        if (billingClient.isReady) {
            queryActiveSubscriptions()
        } else {
            connectAndQuery(productIds)
        }
    }

    fun launchSubscriptionFlow(
        activity: Activity,
        productId: String,
        obfuscatedUid: String?,
    ): Boolean {
        val details = detailsCache[productId]
        if (details == null) {
            onStatusMessage("Plano ainda nao carregado no Google Play. Configure o SKU '$productId' no Play Console.")
            return false
        }
        val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
        if (offerToken.isNullOrBlank()) {
            onStatusMessage("Nenhuma oferta anual ativa encontrada para '$productId'.")
            return false
        }
        val params = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()
        val builder = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(params))
        if (!obfuscatedUid.isNullOrBlank()) {
            builder.setObfuscatedAccountId(obfuscatedUid.take(64))
        }
        val res = billingClient.launchBillingFlow(activity, builder.build())
        return res.responseCode == BillingClient.BillingResponseCode.OK
    }

    private fun querySubscriptionProducts(ids: List<String>) {
        if (ids.isEmpty()) return
        val list = ids.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val query = QueryProductDetailsParams.newBuilder()
            .setProductList(list)
            .build()
        billingClient.queryProductDetailsAsync(query) { result, detailsResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            val prices = mutableMapOf<String, String>()
            detailsResult.productDetailsList.forEach { pd ->
                detailsCache[pd.productId] = pd
                val formatted = pd.subscriptionOfferDetails
                    ?.firstOrNull()
                    ?.pricingPhases
                    ?.pricingPhaseList
                    ?.lastOrNull()
                    ?.formattedPrice
                if (!formatted.isNullOrBlank()) {
                    prices[pd.productId] = formatted
                }
            }
            _state.value = _state.value.copy(formattedPricesById = prices)
        }
    }

    private fun queryActiveSubscriptions() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            val hasPending = purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }
            _state.value = _state.value.copy(hasPendingPurchase = hasPending)
            purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .forEach { handlePurchase(it) }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            _state.value = _state.value.copy(hasPendingPurchase = true)
            onStatusMessage("Pagamento pendente no Google Play. Assim que compensar, a protecao sera liberada.")
            return
        }
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val productId = purchase.products.firstOrNull() ?: return
        val token = purchase.purchaseToken
        if (!inFlightTokens.add(token)) return

        onSubscriptionReadyToVerify(
            productId,
            purchase.orderId.orEmpty(),
            token,
            {
                if (!purchase.isAcknowledged) {
                    val ackParams = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(token)
                        .build()
                    billingClient.acknowledgePurchase(ackParams) {
                        inFlightTokens.remove(token)
                    }
                } else {
                    inFlightTokens.remove(token)
                }
                _state.value = _state.value.copy(hasPendingPurchase = false)
            },
            {
                inFlightTokens.remove(token)
            },
        )
    }

    fun endConnection() {
        runCatching { billingClient.endConnection() }
    }
}
