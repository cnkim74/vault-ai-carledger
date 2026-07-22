package com.cnkim74.wheelet.data

/** 차종·연료별 추천 정비 항목 (iOS MaintenancePresets 포팅, 간소화). */
object MaintenancePresets {
    fun items(category: String?, ev: Boolean): List<String> = when (category) {
        "motorcycle" -> listOf(
            "엔진오일", "오일필터", "체인 급유", "체인 조정", "앞 타이어", "뒤 타이어",
            "브레이크 패드", "에어필터", "스파크플러그", "배터리",
        )
        "scooter" -> listOf(
            "엔진오일", "구동벨트", "앞 타이어", "뒤 타이어", "브레이크 패드", "에어필터", "배터리",
        )
        else -> if (ev) listOf(
            "타이어 위치교환", "타이어 교체", "브레이크 패드", "에어컨 필터", "와이퍼", "실내필터", "정기 점검",
        ) else listOf(
            "엔진오일", "오일필터", "에어클리너", "점화플러그", "브레이크 패드",
            "타이어 교체", "와이퍼", "배터리", "정기 점검",
        )
    }
}

/** 항목별 권장 교체 주기(km) — 대략치. */
val MAINT_INTERVALS_KM: Map<String, Int> = mapOf(
    "엔진오일" to 8000, "오일필터" to 8000, "에어클리너" to 20000, "에어필터" to 12000,
    "점화플러그" to 40000, "스파크플러그" to 12000, "미션오일" to 60000, "구동벨트" to 20000,
    "브레이크 패드" to 30000, "타이어 교체" to 50000, "타이어 위치교환" to 10000,
    "앞 타이어" to 15000, "뒤 타이어" to 12000, "부동액" to 40000, "연료필터" to 40000,
    "와이퍼" to 12000, "배터리" to 40000, "에어컨 필터" to 12000, "실내필터" to 12000,
    "냉각수 점검" to 20000, "정기 점검" to 15000, "체인 급유" to 800, "체인 조정" to 1500,
)

/** 정비 항목 상태 — 최근 정비일 + 다음 점검까지 남은 거리(km, 알 수 있으면). */
data class MaintItem(val name: String, val lastDate: String?, val remainingKm: Int?) {
    val isOverdue: Boolean get() = remainingKm != null && remainingKm < 0
}

/**
 * 추천 정비 항목에 최근 정비 기록(제목 매칭)의 날짜와,
 * 주행거리가 있으면 다음 점검까지 남은 거리를 계산한다.
 */
fun maintenanceChecklist(vehicle: Vehicle, records: List<VaultRecord>): List<MaintItem> {
    val maint = records.filter { it.kind == "maintenance" }
    val cur = vehicle.odometerKm
    return MaintenancePresets.items(vehicle.category, vehicle.isEv).map { item ->
        val matches = maint.filter { it.title.contains(item) }
        val last = matches.maxByOrNull { it.occurredAt }
        val lastOdo = matches.mapNotNull { it.odometerKm }.maxOrNull()
        val interval = MAINT_INTERVALS_KM[item]
        val remaining = if (lastOdo != null && interval != null) lastOdo + interval - cur else null
        MaintItem(item, last?.occurredAt?.take(10), remaining)
    }
}
