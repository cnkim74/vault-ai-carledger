package com.cnkim74.wheelet.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.R
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.GoldLight

/** 로고 글꼴 — Great Vibes (OFL, assets/licenses/GreatVibes-OFL.txt). iOS 아이콘·로고와 같은 글꼴. */
val BrandFont = FontFamily(Font(R.font.great_vibes))

val GoldBrush = Brush.linearGradient(listOf(GoldLight, Gold))

/** 'Carage' 필기체 로고 + 은은한 금빛 번짐 (iOS brandFont + brandGlow). */
@Composable
fun BrandLogo(size: TextUnit = 34.sp, modifier: Modifier = Modifier) {
    Text(
        "Carage",
        modifier = modifier,
        style = TextStyle(
            fontFamily = BrandFont,
            fontSize = size,
            brush = GoldBrush,
            shadow = Shadow(color = Gold.copy(alpha = 0.55f), offset = Offset.Zero, blurRadius = 16f),
        ),
    )
}

/** 공용 카드 모양 */
fun Modifier.card(border: Color = CardBorder, radius: Int = 16): Modifier =
    this.fillMaxWidth()
        .clip(RoundedCornerShape(radius.dp))
        .background(CardBg)
        .border(1.dp, border, RoundedCornerShape(radius.dp))
        .padding(16.dp)
