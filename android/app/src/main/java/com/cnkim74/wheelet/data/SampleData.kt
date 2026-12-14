package com.cnkim74.wheelet.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 화면 확인·스토어 스크린샷용 샘플 (디버그 빌드 전용, 서버에 쓰지 않음).
 * 실행: adb shell am start -n com.cnkim74.wheelet/.MainActivity --es sample 1
 * 서버가 차량 0대를 돌려줄 때만 메모리에 들어간다 (iOS STORE_SAMPLE과 같은 규칙).
 */
object SampleData {
    /** MainActivity가 디버그 빌드에서만 켠다. */
    @Volatile var enabled = false

    fun vehicle(today: LocalDate = LocalDate.now()) = Vehicle(
        id = "sample-vehicle",
        name = "Model Y Long Range",
        plate = "62가 3817",
        maker = "테슬라",
        model = "Model Y",
        fuelType = "전기차",
        odometerKm = 31_200,
        battery = 76,
        year = 2025,
        category = "car",
        ownership = "rent",
        odometerStartKm = 0,
        leaseLimitKm = 60_000,
        leaseOverFeeWon = 150,
        monthlyFeeWon = 890_000,
        contractStart = "2025-06-01",
        contractEnd = "2028-06-01",
    )

    fun records(today: LocalDate = LocalDate.now()): List<VaultRecord> {
        val zone = ZoneId.systemDefault()
        val out = mutableListOf<VaultRecord>()
        var n = 0
        fun add(day: LocalDate, hour: Int, kind: String, title: String, won: Int?, odo: Int? = null,
                km: Double? = null, location: String? = null) {
            if (day.isAfter(today)) return
            val at = LocalDateTime.of(day, java.time.LocalTime.of(hour, 10)).atZone(zone).toOffsetDateTime().toString()
            out += VaultRecord(id = "sample-${n++}", kind = kind, title = title, amountWon = won,
                occurredAt = at, odometerKm = odo, distanceKm = km, location = location)
        }
        val year = today.year
        for (m in 1..12) {
            val base = 17_800 + (m - 1) * 1_120
            val sc = intArrayOf(18_400, 21_300, 16_900, 23_100, 19_800, 24_600, 22_000, 17_500, 20_700, 18_900, 21_800, 19_300)[m - 1]
            add(LocalDate.of(year, m, 3), 19, "charge", "슈퍼차저 · 42kWh", sc, odo = base + 90, location = "슈퍼차저 강남")
            add(LocalDate.of(year, m, 9), 22, "charge", "완속충전 · 38kWh", 7_400 + m * 120, location = "집")
            add(LocalDate.of(year, m, 16), 20, "charge", "슈퍼차저 · 35kWh", sc - 3_100, location = "슈퍼차저 판교")
            add(LocalDate.of(year, m, 23), 23, "charge", "완속충전 · 40kWh", 7_900 + m * 90, odo = base + 820, location = "집")
            if (m % 2 == 0) add(LocalDate.of(year, m, 12), 8, "drive", "출장 · 고속도로 통행료", 12_600, km = 214.0)
        }
        add(LocalDate.of(year, 3, 18), 11, "maintenance", "타이어 위치교환", 40_000, odo = 20_100)
        add(LocalDate.of(year, 8, 7), 14, "maintenance", "에어컨 필터 교체", 35_000, odo = 26_000)
        add(LocalDate.of(year, 11, 21), 10, "maintenance", "와이퍼 교체", 28_000, odo = 29_900)
        add(today, 8, "drive", "출근", null, km = 18.4)
        return out.sortedByDescending { it.occurredAt }
    }
}
