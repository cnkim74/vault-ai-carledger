package com.cnkim74.wheelet.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Orange
import com.cnkim74.wheelet.ui.theme.TextMain

/** 불러오기 실패 안내 + 다시 시도. 빈 화면과 구분해서 보여 준다. */
@Composable
fun LoadFailedBanner(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.card(border = Orange.copy(alpha = 0.4f)), verticalAlignment = Alignment.CenterVertically) {
        Text(message, color = TextMain, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(
            "다시 시도", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { onRetry() },
        )
    }
}
