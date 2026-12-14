package com.cnkim74.wheelet.ui.recap

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.cnkim74.wheelet.data.Vehicle
import com.cnkim74.wheelet.data.VaultRecord
import com.cnkim74.wheelet.data.YearRecap
import com.cnkim74.wheelet.ui.common.BrandLogo
import com.cnkim74.wheelet.ui.common.GoldBrush
import com.cnkim74.wheelet.ui.common.grouped
import com.cnkim74.wheelet.ui.common.won
import com.cnkim74.wheelet.ui.theme.BgBottom
import com.cnkim74.wheelet.ui.theme.BgTop
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.TextMain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val Silver = Color(0xFFC9C9CE)
private val Muted2 = Color(0xFFA5A5AA)

/**
 * 연간 결산 화면 — 선택 차량의 한 해 기록을 세로형 카드(9:16)로 보여주고 이미지로 공유한다 (iOS YearRecapView).
 * 수치 계산은 YearRecap이 맡고, 여기서는 불러오기·표시·공유만 한다.
 */
@Composable
fun YearRecapScreen(
    vehicle: Vehicle,
    loadRecords: suspend (year: Int) -> List<VaultRecord>,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }
    val year = remember { YearRecap.featuredYear() }
    var recap by remember { mutableStateOf<YearRecap?>(null) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var sharing by remember { mutableStateOf(false) }

    LaunchedEffect(vehicle.id) {
        val records = loadRecords(year)
        recap = YearRecap.make(year, vehicle, records)
    }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("닫기", color = Gold, fontSize = 15.sp, modifier = Modifier.clickable { onClose() })
            Text("$year 내 차 결산", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(32.dp))
        }
        val r = recap
        when {
            r == null -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Gold)
                Spacer(Modifier.height(12.dp))
                Text("결산을 불러오는 중…", color = Muted, fontSize = 12.sp)
            }
            r.isEmpty -> EmptyState(year, vehicle.name)
            else -> {
                // 카드: 360×640dp를 밀도 3으로 그려 1080×1920px로 공유. 화면에는 맞게 줄여 보인다.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val cardPx = with(LocalDensity.current) { 1080f.toDp() to 1920f.toDp() }
                    val scale = minOf(maxWidth / cardPx.first, maxHeight / cardPx.second)
                    Box(
                        Modifier.requiredSize(cardPx.first, cardPx.second)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(RoundedCornerShape(22.dp / scale))
                    ) {
                        Box(
                            Modifier.drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            }
                        ) {
                            CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                                RecapCard(r, vehicle.name)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (r.recordCount < 5) "기록 ${r.recordCount}건으로 만든 결산이에요. 기록이 쌓이면 더 정확해져요."
                    else "결산은 이 차량에 입력된 기록으로만 계산해요. 금액이 없는 기록은 지출에 포함되지 않아요.",
                    color = Muted, fontSize = 10.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(GoldBrush)
                        .clickable(enabled = !sharing) {
                            sharing = true
                            scope.launch {
                                val ok = runCatching {
                                    val bmp = layer.toImageBitmap().asAndroidBitmap()
                                    shareImage(ctx, bmp, year)
                                }.isSuccess
                                if (!ok) Toast.makeText(ctx, "이미지를 만들지 못했어요. 다시 시도해 주세요.", Toast.LENGTH_SHORT).show()
                                sharing = false
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (sharing) "이미지 만드는 중…" else "이미지로 공유", color = Ink, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private suspend fun shareImage(ctx: Context, bmp: Bitmap, year: Int) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        File(dir, "carage-recap-$year.png").also { f ->
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, "$year 내 차 결산")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "$year 내 차 결산").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun EmptyState(year: Int, vehicleName: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text("${year}년 기록이 아직 없어요", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (vehicleName.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(vehicleName, color = Silver, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text("충전·주유·정비 기록을 추가하면 이 차의 결산을 볼 수 있어요.", color = Muted, fontSize = 12.5.sp,
            textAlign = TextAlign.Center)
    }
}

private val dayFmt = DateTimeFormatter.ofPattern("yyyy.M.d")
private fun dayText(t: LocalDateTime) = t.format(dayFmt)

/** 공유용 결산 카드 — 고정 크기 360×640dp(9:16). */
@Composable
fun RecapCard(recap: YearRecap, vehicleName: String) {
    Box(
        Modifier.size(360.dp, 640.dp)
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
            .drawWithContent {
                drawRect(
                    Brush.radialGradient(
                        listOf(Gold.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width, 0f), radius = 320.dp.toPx(),
                    )
                )
                drawRoundRect(
                    Gold.copy(alpha = 0.22f),
                    topLeft = Offset(12.dp.toPx(), 12.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width - 24.dp.toPx(), size.height - 24.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                )
                drawContent()
            }
            .padding(start = 28.dp, end = 28.dp, top = 34.dp, bottom = 28.dp)
    ) {
        // 기록 종류에 따라 내용 높이가 달라지므로, 넘치면 비율을 유지한 채 축소해 카드 안에 맞춘다.
        FitToHeight(Modifier.fillMaxSize().padding(bottom = 50.dp)) {
            Column(Modifier.fillMaxWidth()) {
                // 제목 · 차량명 · 기간
                Text("${recap.year} 내 차 결산", style = androidx.compose.ui.text.TextStyle(brush = GoldBrush),
                    fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (vehicleName.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(vehicleName, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Text("${dayText(recap.periodStart)} – ${dayText(recap.periodEnd)} · 기록 ${recap.recordCount}건",
                    color = Muted, fontSize = 10.5.sp, maxLines = 1)

                // 총 지출
                Spacer(Modifier.height(18.dp))
                Text("총 지출", color = Muted, fontSize = 12.sp)
                Text(if (recap.hasSpend) won(recap.totalSpend) else "—", color = TextMain, fontSize = 34.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                if (!recap.hasSpend) Text("금액 기록 없음", color = Muted, fontSize = 10.sp)

                // 지출 구성 (합 = 총 지출)
                if (recap.spendBreakdown.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.tile(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        recap.spendBreakdown.forEach { (cat, amount) ->
                            Row(Modifier.fillMaxWidth()) {
                                Text(cat.label, color = Muted2, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                                Text(won(amount), color = TextMain, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 주행거리 · km당 비용
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val d = recap.distance
                    Tile(
                        "주행거리", d?.let { "${grouped(it.km)} km" } ?: "—",
                        when (val b = d?.basis) {
                            null -> "주행거리 기록 없음"
                            is YearRecap.DistanceBasis.Odometer -> "${dayText(b.since)} 이후"
                            YearRecap.DistanceBasis.DriveRecords -> "주행 기록 합계"
                        },
                        Modifier.weight(1f),
                    )
                    Tile(
                        "km당 비용", recap.costPerKm?.let { won(it) } ?: "—",
                        if (recap.costPerKm != null) "기록된 금액 기준" else "계산할 기록이 부족해요",
                        Modifier.weight(1f),
                    )
                }

                // 월별 지출
                recap.topMonth?.let { (topM, topAmount) ->
                    Spacer(Modifier.height(16.dp))
                    Text("월별 지출", color = Muted, fontSize = 10.5.sp)
                    Spacer(Modifier.height(8.dp))
                    val peak = maxOf(1, recap.monthlySpend.max())
                    Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.Bottom) {
                        for (i in 0 until 12) {
                            val amount = recap.monthlySpend[i]
                            val isTop = topM == i + 1
                            val h = if (amount > 0) maxOf(3f, 28f * amount / peak) else 2f
                            Box(
                                Modifier.weight(1f).height(h.dp).clip(RoundedCornerShape(3.dp)).background(
                                    when {
                                        isTop -> GoldBrush
                                        amount > 0 -> Brush.linearGradient(listOf(Gold.copy(alpha = 0.32f), Gold.copy(alpha = 0.32f)))
                                        else -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.07f)))
                                    }
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in 0 until 12) {
                            Text("${i + 1}", Modifier.weight(1f), color = if (topM == i + 1) Gold else Muted,
                                fontSize = 7.5.sp, textAlign = TextAlign.Center, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("가장 많이 쓴 달 ${topM}월 · ${won(topAmount)}", color = TextMain, fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                // 충전 유형 비중
                recap.chargeMix?.let { mix ->
                    Spacer(Modifier.height(16.dp))
                    Text("충전 ${mix.total}회", color = Muted, fontSize = 10.5.sp)
                    Spacer(Modifier.height(8.dp))
                    val parts = listOf(
                        Triple("슈퍼차저", mix.supercharger, Gold),
                        Triple("완속", mix.slow, Silver),
                        Triple("그 외", mix.other, Color.White.copy(alpha = 0.18f)),
                    ).filter { it.second > 0 }
                    Row(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        parts.forEach { (_, count, color) ->
                            Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(color))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        parts.forEach { (label, count, color) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                                Spacer(Modifier.width(5.dp))
                                Text("$label ${mix.percent(count)}%", color = TextMain, fontSize = 10.5.sp)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            BrandLogo(size = 32.sp)
            Spacer(Modifier.weight(1f))
            Text("${recap.year}", color = Muted, fontSize = 11.sp)
        }
    }
}

/**
 * 자식을 높이 제한 없이 재고, 주어진 높이를 넘으면 좌상단 기준으로 축소해 배치한다.
 * 축소하면 폭이 남으므로, 축소 후 폭이 꽉 차도록 넓힌 폭으로 한 번 더 잰다.
 */
@Composable
private fun FitToHeight(modifier: Modifier, content: @Composable () -> Unit) {
    SubcomposeLayout(modifier.clipToBounds()) { constraints ->
        val maxW = constraints.maxWidth
        val maxH = constraints.maxHeight
        var placeable = subcompose("natural", content).first().measure(Constraints(minWidth = maxW, maxWidth = maxW))
        var scale = 1f
        if (placeable.height > maxH) {
            val w = (maxW * placeable.height.toFloat() / maxH).toInt()
            placeable = subcompose("fitted", content).first().measure(Constraints(minWidth = w, maxWidth = w))
            scale = minOf(maxW.toFloat() / w, maxH.toFloat() / placeable.height)
        }
        val p = placeable
        layout(maxW, maxH) {
            p.placeWithLayer(0, 0) {
                scaleX = scale; scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

private fun Modifier.tile(): Modifier = this.fillMaxWidth()
    .clip(RoundedCornerShape(14.dp))
    .background(Color.White.copy(alpha = 0.04f))
    .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
    .padding(horizontal = 12.dp, vertical = 11.dp)

@Composable
private fun Tile(label: String, value: String, caption: String, modifier: Modifier) {
    Column(modifier.tile().heightIn(min = 50.dp)) {
        Text(label, color = Muted, fontSize = 10.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(caption, color = Muted2, fontSize = 8.5.sp, maxLines = 1)
    }
}
