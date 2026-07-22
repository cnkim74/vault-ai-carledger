package com.cnkim74.wheelet.ui.common

import java.text.NumberFormat
import java.util.Locale

/** 천단위 콤마 (원화 표시 공용). */
fun grouped(n: Int): String = NumberFormat.getInstance(Locale.KOREA).format(n)

/** 기록 종류 코드 → 한국어 라벨. */
fun kindLabel(kind: String): String = when (kind) {
    "charge" -> "충전"
    "fuel" -> "주유"
    "maintenance" -> "정비"
    "drive" -> "주행"
    else -> kind
}
