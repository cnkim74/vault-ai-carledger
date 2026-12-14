package com.cnkim74.wheelet.ui.common

import com.cnkim74.wheelet.data.VaultRecord
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 천단위 콤마 (원화 표시 공용). */
fun grouped(n: Int): String = NumberFormat.getInstance(Locale.KOREA).format(n)

fun won(n: Int): String = "₩${grouped(n)}"

/** 기록 종류 코드 → 한국어 라벨. */
fun kindLabel(kind: String): String = when (kind) {
    "charge" -> "충전"
    "fuel" -> "주유"
    "maintenance" -> "정비"
    "drive" -> "주행"
    else -> kind
}

private val recordTimeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** 기록 시각을 기기 시간대로 표시 (서버 값은 UTC라 그대로 자르면 9시간 어긋난다). */
fun recordTime(r: VaultRecord): String =
    r.occurredLocal?.format(recordTimeFmt) ?: r.occurredAt.take(16).replace("T", " ")
