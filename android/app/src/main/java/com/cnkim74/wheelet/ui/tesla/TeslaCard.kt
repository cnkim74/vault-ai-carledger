package com.cnkim74.wheelet.ui.tesla

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.data.TeslaService
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.TextMain
import kotlinx.coroutines.launch

/** 테슬라 연동 카드 — 연결(브라우저 OAuth) + 충전이력 가져오기. */
@Composable
fun TeslaCard(vehicleId: String?, onReload: () -> Unit, onPremium: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg)
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp)).padding(16.dp)
    ) {
        Text("테슬라 연동", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text("테슬라 계정을 연결하면 슈퍼차저 충전 이력을 기록으로 가져올 수 있어요.", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))

        if (!com.cnkim74.wheelet.data.Billing.isPremium) {
            Filled("👑 프리미엄으로 연결하기", Modifier.fillMaxWidth()) { onPremium() }
            return@Column
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // 연결 (브라우저 OAuth)
            Outline("테슬라 연결", Modifier.weight(1f)) {
                if (busy) return@Outline
                busy = true; status = "연결 창을 여는 중…"
                scope.launch {
                    val url = TeslaService.authUrl()
                    busy = false
                    if (url != null) {
                        status = "브라우저에서 로그인하세요"
                        CustomTabsIntent.Builder().build().launchUrl(ctx, Uri.parse(url))
                    } else status = "연결 URL을 받지 못했어요"
                }
            }
            // 충전이력 가져오기
            Filled("충전이력 가져오기", Modifier.weight(1f)) {
                val vid = vehicleId ?: return@Filled
                if (busy) return@Filled
                busy = true; status = "가져오는 중…"
                scope.launch {
                    val r = TeslaService.importCharging(vid)
                    busy = false
                    status = when {
                        r.imported != null && r.imported > 0 -> { onReload(); "충전 ${r.imported}건 가져왔어요" }
                        r.imported != null -> "새 충전 내역이 없어요"
                        r.error == "not_connected" || r.error == "reauth" -> "먼저 테슬라를 연결하세요"
                        r.error == "scope" -> "충전 이력 권한이 없어요"
                        else -> r.message ?: "가져오지 못했어요"
                    }
                }
            }
        }
        status?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun Outline(text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .border(1.dp, Gold, RoundedCornerShape(12.dp)).clickable { onClick() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { Text(text, color = Gold, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Filled(text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(Gold).clickable { onClick() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { Text(text, color = Ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
}
