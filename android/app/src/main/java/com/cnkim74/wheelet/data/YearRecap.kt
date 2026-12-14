package com.cnkim74.wheelet.data

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 연간 결산 — 한 해의 기록에서 계산한 요약 수치 (iOS YearRecap.swift 이식).
 * 화면과 분리된 순수 계산이라 단위 테스트(YearRecapTest)로 검증한다.
 * 기록으로 뒷받침되지 않는 값(절약액 등)은 만들지 않고, 근거가 부족하면 null로 둔다.
 */
data class YearRecap(
    val year: Int,
    /** 집계 구간 [periodStart, periodEnd]. 올해면 끝이 계산 시점, 지난 해면 12월 31일. */
    val periodStart: LocalDateTime,
    val periodEnd: LocalDateTime,
    val recordCount: Int,
    /** 금액이 입력된 기록 수 (0이면 지출 수치를 보여주지 않는다) */
    val spendRecordCount: Int,
    val totalSpend: Int,
    val chargeSpend: Int,
    val fuelSpend: Int,
    val maintenanceSpend: Int,
    val otherSpend: Int,
    /** 1~12월 지출 (index 0 = 1월) */
    val monthlySpend: List<Int>,
    val distance: Distance?,
    /** 주행거리 산출 구간의 지출 ÷ 그 구간 주행거리. 근거가 부족하면 null. */
    val costPerKm: Int?,
    /** 충전 기록이 있고 슈퍼차저·완속으로 분류된 기록이 하나라도 있을 때만. */
    val chargeMix: ChargeMix?,
) {
    sealed interface DistanceBasis {
        /** 누적 주행거리 차이. since의 값부터 until의 값까지. */
        data class Odometer(val since: LocalDateTime, val until: LocalDateTime) : DistanceBasis
        /** 주행 기록의 거리 합계 */
        data object DriveRecords : DistanceBasis
    }

    data class Distance(val km: Int, val basis: DistanceBasis)

    data class ChargeMix(val supercharger: Int, val slow: Int, val other: Int) {
        val total: Int get() = supercharger + slow + other
        fun percent(count: Int): Int =
            if (total <= 0) 0 else Math.round(count.toDouble() / total * 100).toInt()
    }

    enum class SpendCategory(val label: String) { CHARGE("충전"), FUEL("주유"), MAINTENANCE("정비"), OTHER("기타") }

    val isEmpty: Boolean get() = recordCount == 0
    val hasSpend: Boolean get() = spendRecordCount > 0

    /** 카드에 보여 주는 지출 구성 — 금액이 있는 종류를 빠짐없이 담아서 합이 항상 totalSpend와 같다. */
    val spendBreakdown: List<Pair<SpendCategory, Int>>
        get() = listOf(
            SpendCategory.CHARGE to chargeSpend, SpendCategory.FUEL to fuelSpend,
            SpendCategory.MAINTENANCE to maintenanceSpend, SpendCategory.OTHER to otherSpend,
        ).filter { it.second > 0 }

    /** 지출이 가장 컸던 달 (month 1~12, amount). 지출이 없으면 null, 같은 금액이면 앞선 달. */
    val topMonth: Pair<Int, Int>?
        get() {
            val best = monthlySpend.maxOrNull() ?: return null
            if (best <= 0) return null
            return (monthlySpend.indexOf(best) + 1) to best
        }

    enum class ChargeType { SUPERCHARGER, SLOW, OTHER }

    companion object {
        /** km당 비용을 내기 위한 최소 주행거리. 이보다 짧으면 수치가 튀어서 보여주지 않는다. */
        const val MIN_KM_FOR_COST_PER_KM = 100

        /** 결산 대상 연도 — 1월에는 지난 해 전체를, 그 외에는 올해(1/1~현재)를 본다. */
        fun featuredYear(asOf: LocalDate = LocalDate.now()): Int =
            if (asOf.monthValue == 1) asOf.year - 1 else asOf.year

        /** 홈 배너를 띄우는 시기 (12월·1월) */
        fun isSeason(asOf: LocalDate = LocalDate.now()): Boolean =
            asOf.monthValue == 12 || asOf.monthValue == 1

        /**
         * @param records 차량의 기록. 다른 해의 기록이 섞여 있어도 해당 연도만 골라 쓴다.
         * @param asOf 계산 시점. 올해 결산이면 이 시점까지만 집계한다.
         */
        fun make(
            year: Int,
            vehicle: Vehicle,
            records: List<VaultRecord>,
            asOf: LocalDateTime = LocalDateTime.now(),
        ): YearRecap {
            val start = LocalDateTime.of(year, 1, 1, 0, 0)
            val end = LocalDateTime.of(year + 1, 1, 1, 0, 0)
            val isCurrentYear = !asOf.isBefore(start) && asOf.isBefore(end)
            // 지난 해면 그 해의 마지막 순간까지, 올해면 지금까지
            val periodEnd = if (isCurrentYear) asOf else end.minusSeconds(1)

            val inYear = records
                .mapNotNull { r -> r.occurredLocal?.let { r to it } }
                .filter { (_, t) -> !t.isBefore(start) && !t.isAfter(periodEnd) }
                .sortedBy { it.second }

            var charge = 0; var fuel = 0; var maint = 0; var other = 0; var spendCount = 0
            val monthly = MutableList(12) { 0 }
            for ((r, t) in inYear) {
                val amount = r.amountWon ?: continue
                if (amount <= 0) continue
                spendCount++
                when (r.kind) {
                    "charge" -> charge += amount
                    "fuel" -> fuel += amount
                    "maintenance" -> maint += amount
                    else -> other += amount
                }
                monthly[t.monthValue - 1] += amount
            }

            val distance = distance(inYear, vehicle, start, periodEnd, isCurrentYear)
            return YearRecap(
                year = year, periodStart = start, periodEnd = periodEnd,
                recordCount = inYear.size, spendRecordCount = spendCount,
                totalSpend = charge + fuel + maint + other,
                chargeSpend = charge, fuelSpend = fuel, maintenanceSpend = maint, otherSpend = other,
                monthlySpend = monthly, distance = distance,
                costPerKm = costPerKm(inYear, distance),
                chargeMix = chargeMix(inYear.map { it.first }),
            )
        }

        /**
         * 1순위: 누적 주행거리 차이 — 그 해 가장 이른 주행거리 값(기록 또는 그 해에 시작한 계약의 시작 주행거리)부터
         * 가장 최근 값(올해면 차량의 현재 주행거리)까지. 연초 값이 아닐 수 있어 기준일을 함께 돌려준다.
         * 2순위: 주행 기록의 거리 합계. 둘 다 없으면 null.
         */
        private fun distance(
            inYear: List<Pair<VaultRecord, LocalDateTime>>,
            vehicle: Vehicle,
            start: LocalDateTime,
            periodEnd: LocalDateTime,
            isCurrentYear: Boolean,
        ): Distance? {
            val readings = inYear.mapNotNull { (r, t) ->
                val km = r.odometerKm ?: return@mapNotNull null
                if (km > 0) t to km else null
            }.toMutableList()
            val contractDay = vehicle.contractStart?.let(Vehicle::parseDay)?.atStartOfDay()
            val startKm = vehicle.odometerStartKm
            if (contractDay != null && startKm != null &&
                !contractDay.isBefore(start) && !contractDay.isAfter(periodEnd)
            ) readings += contractDay to startKm
            if (isCurrentYear && vehicle.odometerKm > 0) readings += periodEnd to vehicle.odometerKm
            readings.sortBy { it.first }

            val first = readings.firstOrNull()
            val last = readings.lastOrNull()
            if (first != null && last != null && last.first.isAfter(first.first) && last.second > first.second) {
                return Distance(last.second - first.second, DistanceBasis.Odometer(first.first, last.first))
            }
            val driven = inYear.filter { it.first.kind == "drive" }.sumOf { it.first.distanceKm ?: 0.0 }
            if (driven >= 1) return Distance(Math.round(driven).toInt(), DistanceBasis.DriveRecords)
            return null
        }

        /** 주행거리를 잰 구간과 같은 구간의 지출만 나눈다. 주행 기록 합계 기준이면 계산하지 않는다. */
        private fun costPerKm(inYear: List<Pair<VaultRecord, LocalDateTime>>, distance: Distance?): Int? {
            if (distance == null || distance.km < MIN_KM_FOR_COST_PER_KM) return null
            val basis = distance.basis as? DistanceBasis.Odometer ?: return null
            val spend = inYear
                .filter { (_, t) -> !t.isBefore(basis.since) && !t.isAfter(basis.until) }
                .sumOf { maxOf(0, it.first.amountWon ?: 0) }
            if (spend <= 0) return null
            return Math.round(spend.toDouble() / distance.km).toInt()
        }

        /** 슈퍼차저: 제목·장소에 슈퍼차저, 또는 테슬라 임포트 태그. 완속: 제목의 "완속". */
        fun chargeType(r: VaultRecord): ChargeType {
            val location = (r.location ?: "").lowercase()
            val tag = (r.tag ?: "").lowercase()
            if (r.title.contains("슈퍼차저") || location.contains("슈퍼차저") ||
                location.contains("supercharger") || tag.contains("tesla")
            ) return ChargeType.SUPERCHARGER
            if (r.title.contains("완속")) return ChargeType.SLOW
            return ChargeType.OTHER
        }

        private fun chargeMix(inYear: List<VaultRecord>): ChargeMix? {
            var sc = 0; var slow = 0; var other = 0
            for (r in inYear) {
                if (r.kind != "charge") continue
                when (chargeType(r)) {
                    ChargeType.SUPERCHARGER -> sc++
                    ChargeType.SLOW -> slow++
                    ChargeType.OTHER -> other++
                }
            }
            if (sc + slow == 0) return null
            return ChargeMix(sc, slow, other)
        }
    }
}
