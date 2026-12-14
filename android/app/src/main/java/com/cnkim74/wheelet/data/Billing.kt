package com.cnkim74.wheelet.data

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/**
 * Google Play Billing (구독) 래퍼 — iOS의 PremiumStore/StoreKit에 대응.
 *
 * Play Console에서 만들어야 하는 것 (StoreKit과 완전히 별개):
 *   - 구독 상품 1개, 상품 ID = "premium"
 *   - 기본 요금제(base plan) 2개: "monthly"(P1M), "yearly"(P1Y)
 *   - 무료체험은 각 base plan의 "혜택(offer)"으로 추가 (예: 7일 무료)
 *
 * 실제 구매 테스트는 내부 테스트 트랙 업로드 + 라이선스 테스터 계정이 필요.
 * (에뮬레이터에서는 상품이 안 뜨고 '불러올 수 없어요' 상태가 정상.)
 */
object Billing {
    const val SUB_PRODUCT_ID = "premium"

    data class Plan(
        val basePlanId: String,   // "monthly" / "yearly"
        val label: String,        // "월간" / "연간"
        val price: String,        // "₩3,900"
        val period: String,       // "월" / "년"
        val hasTrial: Boolean,    // 무료체험 혜택 존재 여부
        val offerToken: String,
        val product: ProductDetails,
    )

    var isPremium by mutableStateOf(false); private set
    var plans by mutableStateOf<List<Plan>>(emptyList()); private set
    var ready by mutableStateOf(false); private set
    var loadError by mutableStateOf<String?>(null); private set

    private var client: BillingClient? = null

    private val purchasesListener = PurchasesUpdatedListener { result, purchases ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            purchases.forEach { handlePurchase(it) }
        }
    }

    /** 앱 시작 시 1회 호출 (MainActivity). */
    fun start(ctx: Context) {
        if (client != null) return
        val c = BillingClient.newBuilder(ctx.applicationContext)
            .setListener(purchasesListener)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .build()
        client = c
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    ready = true
                    queryProducts()
                    queryEntitlement()
                } else {
                    loadError = result.debugMessage.ifBlank { "결제 서비스에 연결할 수 없어요." }
                }
            }

            override fun onBillingServiceDisconnected() {
                ready = false
            }
        })
    }

    private fun queryProducts() {
        val c = client ?: return
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(SUB_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            ).build()
        c.queryProductDetailsAsync(params) { result, queryResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                loadError = "상품을 불러올 수 없어요."
                return@queryProductDetailsAsync
            }
            val pd = queryResult.productDetailsList.firstOrNull()
            if (pd == null) {
                plans = emptyList()
                loadError = "구독 상품이 아직 등록되지 않았어요."
                return@queryProductDetailsAsync
            }
            val offers = pd.subscriptionOfferDetails ?: emptyList()
            plans = offers.mapNotNull { offer ->
                val phases = offer.pricingPhases.pricingPhaseList
                // 마지막 단계 = 정가(무료체험/할인 이후). 무료(0원) 단계가 있으면 체험 존재.
                val paid = phases.lastOrNull() ?: return@mapNotNull null
                val hasTrial = phases.any { it.priceAmountMicros == 0L }
                val yearly = paid.billingPeriod.contains("Y")
                Plan(
                    basePlanId = offer.basePlanId,
                    label = if (yearly) "연간" else "월간",
                    price = paid.formattedPrice,
                    period = if (yearly) "년" else "월",
                    hasTrial = hasTrial,
                    offerToken = offer.offerToken,
                    product = pd,
                )
            }.distinctBy { it.basePlanId }
                .sortedBy { if (it.label == "월간") 0 else 1 }
            loadError = if (plans.isEmpty()) "이용 가능한 요금제가 없어요." else null
        }
    }

    /** 구매 플로우 시작 (Activity 필요). */
    fun purchase(activity: Activity, plan: Plan) {
        val c = client ?: return
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(plan.product)
                        .setOfferToken(plan.offerToken)
                        .build()
                )
            ).build()
        c.launchBillingFlow(activity, params)
    }

    /** 이미 구매한 구독이 있는지 확인 → isPremium 갱신 ("구매 복원"). */
    fun queryEntitlement() {
        val c = client ?: return
        c.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        ) { _, purchases ->
            val active = purchases.any {
                it.purchaseState == Purchase.PurchaseState.PURCHASED
            }
            isPremium = active
            purchases.forEach { handlePurchase(it) }
        }
    }

    private fun handlePurchase(p: Purchase) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) return
        isPremium = true
        if (!p.isAcknowledged) {
            val c = client ?: return
            c.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(p.purchaseToken)
                    .build()
            ) { /* 확인(ack) 완료 */ }
        }
    }
}
