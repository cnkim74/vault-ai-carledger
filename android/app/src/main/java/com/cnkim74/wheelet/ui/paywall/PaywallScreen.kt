package com.cnkim74.wheelet.ui.paywall

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.data.Billing
import com.cnkim74.wheelet.ui.theme.BgTop
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.TextMain

// 안드로이드에 실제로 있는 기능만 적는다 (iOS 전용 기능은 넣지 않음).
private val PERKS = listOf(
    "🚗" to "차량 여러 대 등록·전환",
    "⚡" to "테슬라 계정 연결 · 슈퍼차저 충전 이력 가져오기",
)

/** 프리미엄 페이월 — Google Play Billing 구독 구매 / 복원. iOS PaywallSheet 대응. */
@Composable
fun PaywallScreen(onClose: () -> Unit) {
    val activity = LocalContext.current as? Activity

    Column(
        Modifier.fillMaxSize().background(BgTop)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text("닫기", color = Muted, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onClose() }
                    .padding(horizontal = 8.dp, vertical = 4.dp))
        }

        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(32.dp)).background(Gold),
            contentAlignment = Alignment.Center,
        ) { Text("👑", fontSize = 28.sp) }
        Spacer(Modifier.height(12.dp))
        Text("프리미엄", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("기록·통계·결산·위젯은 무료예요. 프리미엄은 여러 대 관리와 테슬라 연동을 열어요.",
            color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))

        if (Billing.isPremium) {
            PremiumActiveCard(onClose)
            return@Column
        }

        // 혜택 카드
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg)
                .border(1.dp, CardBorder, RoundedCornerShape(16.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PERKS.forEach { (icon, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        Text(icon, color = Gold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(label, color = TextMain, fontSize = 12.5.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // 요금제
        when {
            !Billing.ready && Billing.loadError == null -> Column(
                Modifier.padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = Gold)
                Spacer(Modifier.height(8.dp))
                Text("구독 상품 불러오는 중…", color = Muted, fontSize = 11.sp)
            }

            Billing.plans.isEmpty() -> Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("지금은 구독 상품을 불러올 수 없어요.",
                    color = TextMain, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(Billing.loadError ?: "네트워크를 확인하고 다시 시도해 주세요.",
                    color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                Text("다시 시도", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Gold).clickable { Billing.queryEntitlement() }
                        .padding(vertical = 12.dp),
                )
            }

            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Billing.plans.forEach { plan ->
                    PlanRow(plan) { if (activity != null) Billing.purchase(activity, plan) }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("구매 복원", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { Billing.queryEntitlement() }
                .padding(horizontal = 10.dp, vertical = 6.dp))
        Spacer(Modifier.height(8.dp))
        Text("구독은 Google Play 계정으로 청구되고 해지하기 전까지 같은 금액으로 자동 갱신돼요. 무료 체험은 처음 구독할 때만 적용되며, Google Play > 결제 및 구독에서 언제든 해지할 수 있어요.",
            color = Muted, fontSize = 10.5.sp)
        Spacer(Modifier.height(8.dp))
        val uri = LocalUriHandler.current
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("개인정보처리방침", color = Gold, fontSize = 11.sp,
                modifier = Modifier.clickable { uri.openUri(PRIVACY_URL) }.padding(vertical = 6.dp))
            Text("이용약관", color = Gold, fontSize = 11.sp,
                modifier = Modifier.clickable { uri.openUri(TERMS_URL) }.padding(vertical = 6.dp))
        }
        Spacer(Modifier.height(20.dp))
    }
}

private const val PRIVACY_URL = "https://cnkim74.github.io/vault-ai-carledger/privacy.html"
private const val TERMS_URL = "https://cnkim74.github.io/vault-ai-carledger/terms.html"

@Composable
private fun PlanRow(plan: Billing.Plan, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Gold)
            .clickable { onClick() }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(plan.label, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                buildString {
                    append("${plan.price} / ${plan.period}")
                    if (plan.hasTrial) append(" · 무료체험")
                },
                color = Ink.copy(alpha = 0.8f), fontSize = 11.sp,
            )
        }
        Text("›", color = Ink.copy(alpha = 0.7f), fontSize = 18.sp)
    }
}

@Composable
private fun PremiumActiveCard(onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg)
            .border(1.dp, Gold, RoundedCornerShape(16.dp)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("✓ 프리미엄 이용 중", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("차량 여러 대와 테슬라 연동을 쓸 수 있어요.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        Text("확인", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(Gold).clickable { onClose() }.padding(vertical = 12.dp))
    }
}
