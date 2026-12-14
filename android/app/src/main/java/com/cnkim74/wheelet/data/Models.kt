package com.cnkim74.wheelet.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 차량 (iOS Vehicle 대응, vehicles 테이블) */
@Serializable
data class Vehicle(
    val id: String = "",
    val name: String = "",
    val plate: String? = null,
    val maker: String? = null,
    val model: String? = null,
    @SerialName("fuel_type") val fuelType: String = "가솔린",
    @SerialName("odometer_km") val odometerKm: Int = 0,
    val battery: Int = 0,
    val year: Int? = null,
    val category: String? = "car",
    /** purchase / lease / rent */
    val ownership: String? = "purchase",
    @SerialName("odometer_start_km") val odometerStartKm: Int? = null,
    @SerialName("lease_limit_km") val leaseLimitKm: Int? = null,
    @SerialName("lease_driven_km") val leaseDrivenKm: Int? = null,
    @SerialName("lease_over_fee_won") val leaseOverFeeWon: Int? = null,
    @SerialName("monthly_fee_won") val monthlyFeeWon: Int? = null,
    @SerialName("purchase_price_won") val purchasePriceWon: Int? = null,
    @SerialName("contract_start") val contractStart: String? = null,
    @SerialName("contract_end") val contractEnd: String? = null,
) {
    val isEv: Boolean get() = fuelType.contains("전기")
    val isBike: Boolean get() = category == "motorcycle" || category == "scooter"
    /** 주유 대상(전기·수소 제외)인지 */
    val usesFuel: Boolean get() = fuelType != "전기차" && fuelType != "수소"
    val isContract: Boolean get() = ownership == "lease" || ownership == "rent"

    /**
     * 계약 이후 실제 주행거리 = 누적주행 − 계약 시작 시 주행거리 (음수 방지).
     * odometer/시작값이 유효하지 않으면 레거시 lease_driven_km로 폴백. (iOS leaseDriven)
     */
    val leaseDriven: Int
        get() {
            val start = odometerStartKm ?: 0
            if (odometerKm >= start && (odometerStartKm != null || odometerKm > 0)) {
                return maxOf(0, odometerKm - start)
            }
            return leaseDrivenKm ?: 0
        }

    /** 계약서 기반 약정거리 초과 예측. 계약일·종료일·약정km가 모두 있어야 계산된다. */
    fun leaseProjection(asOf: LocalDate = LocalDate.now()): LeaseProjection? {
        val start = contractStart?.let(::parseDay) ?: return null
        val end = contractEnd?.let(::parseDay) ?: return null
        val limit = leaseLimitKm?.takeIf { it > 0 } ?: return null
        val driven = leaseDriven
        val totalDays = maxOf(1, ChronoUnit.DAYS.between(start, end).toInt())
        val rawElapsed = ChronoUnit.DAYS.between(start, asOf).toInt()
        val elapsed = minOf(maxOf(1, rawElapsed), totalDays)
        val remaining = maxOf(0, totalDays - elapsed)
        val dailyPace = driven.toDouble() / elapsed
        val projectedTotal = Math.round(dailyPace * totalDays).toInt()
        val timeProgress = elapsed.toDouble() / totalDays
        val distProgress = driven.toDouble() / limit
        return LeaseProjection(
            projectedTotalKm = projectedTotal,
            overageKm = projectedTotal - limit,
            allowedToDateKm = Math.round(limit * timeProgress).toInt(),
            drivenKm = driven,
            limitKm = limit,
            dailyPaceKm = dailyPace,
            elapsedDays = elapsed,
            totalDays = totalDays,
            daysRemaining = remaining,
            isOverPace = distProgress > timeProgress,
        )
    }

    companion object {
        fun parseDay(s: String): LocalDate? = runCatching { LocalDate.parse(s.take(10)) }.getOrNull()
    }
}

fun ownershipLabel(o: String?): String = when (o) {
    "lease" -> "리스"
    "rent" -> "렌트"
    else -> "구매"
}

/** 약정거리 초과 예측 결과 (iOS LeaseProjection) */
data class LeaseProjection(
    val projectedTotalKm: Int,
    val overageKm: Int,
    val allowedToDateKm: Int,
    val drivenKm: Int,
    val limitKm: Int,
    val dailyPaceKm: Double,
    val elapsedDays: Int,
    val totalDays: Int,
    val daysRemaining: Int,
    val isOverPace: Boolean,
) {
    /** 오늘까지 적정 주행 대비 현재 주행 비율(%). 100 = 딱 적정, >100 = 초과 페이스. */
    val paceRatioPct: Int
        get() = if (allowedToDateKm <= 0) 0 else Math.round(drivenKm.toDouble() / allowedToDateKm * 100).toInt()

    /** 약정 기준 적정 하루 주행 (약정 ÷ 총 계약일) */
    val allowedDailyKm: Int
        get() = if (totalDays <= 0) 0 else Math.round(limitKm.toDouble() / totalDays).toInt()

    enum class GuideLevel { ON_TRACK, WATCH, OVER, EXCEEDED }

    val guideLevel: GuideLevel
        get() = when {
            drivenKm > limitKm -> GuideLevel.EXCEEDED
            overageKm <= 0 -> GuideLevel.ON_TRACK
            overageKm.toDouble() <= limitKm * 0.03 -> GuideLevel.WATCH
            else -> GuideLevel.OVER
        }

    /** 약정 안에 들어오기 위한 남은 기간 하루 평균. 잔여일이 없거나 이미 넘었으면 null. */
    private val targetDailyPace: Double?
        get() = if (daysRemaining <= 0 || drivenKm > limitKm) null
        else (limitKm - drivenKm).toDouble() / daysRemaining

    // 목표는 내림해서, 안내대로 달리면 약정을 넘지 않게 한다.
    val targetDailyKm: Int? get() = targetDailyPace?.toInt()
    val targetMonthlyKm: Int? get() = targetDailyPace?.let { (it * DAYS_PER_MONTH).toInt() }

    /** 지금보다 한 달에 줄여야 하는 거리. 줄일 필요가 없으면 null. */
    val monthlyReductionKm: Int?
        get() {
            val t = targetDailyPace ?: return null
            if (dailyPaceKm <= t) return null
            return Math.round((dailyPaceKm - t) * DAYS_PER_MONTH).toInt()
        }

    /** 지금 속도로 만료까지 달릴 때의 초과 비용. 초과가 없으면 null. */
    fun estimatedOverFeeWon(feePerKm: Int): Int? =
        if (overageKm > 0 && feePerKm > 0) overageKm * feePerKm else null

    /** 상황별 할 일 */
    fun guideSteps(hasFee: Boolean): List<String> {
        val checkContract = "계약서에서 km당 초과 요금과 정산 시점을 확인하세요."
        val askCompany = "렌트사·리스사에 추가 km 구매, 인수, 연장이 가능한지 문의하세요. 가능 여부는 계약마다 달라요."
        val steps = mutableListOf<String>()
        when (guideLevel) {
            GuideLevel.ON_TRACK -> return listOf("지금 속도를 유지하면 약정 안에 들어와요.")
            GuideLevel.EXCEEDED -> steps += "약정거리를 이미 넘었어요. 남은 주행도 초과 요금 대상일 수 있어요."
            GuideLevel.WATCH -> if (daysRemaining > 365) steps += "남은 기간이 길어 급하게 줄이지 않아도 돼요."
            GuideLevel.OVER -> Unit
        }
        if (!hasFee) steps += checkContract
        steps += if (daysRemaining > 365 && guideLevel != GuideLevel.EXCEEDED) "만료 1년 전쯤 다시 점검하세요."
        else askCompany
        return steps
    }

    private companion object {
        const val DAYS_PER_MONTH = 30.44
    }
}

/** 차량 등록 payload (id/owner_id/created_at 은 서버 기본값 자동 채움) */
@Serializable
data class NewVehicle(
    val name: String,
    @SerialName("fuel_type") val fuelType: String,
    val category: String = "car",
    val ownership: String = "purchase",
    @SerialName("odometer_km") val odometerKm: Int = 0,
    val battery: Int = 0,
    val plate: String? = null,
    val maker: String? = null,
    val model: String? = null,
    val year: Int? = null,
)

/**
 * 차량 수정 payload (iOS VehicleUpsert) — null인 필드는 보내지 않는다(VaultRepository.patchJson).
 * 그래서 비운 칸이 서버의 기존 값을 지우지는 않는다(iOS와 같은 동작).
 */
@Serializable
data class VehicleUpdate(
    val name: String? = null,
    val plate: String? = null,
    @SerialName("fuel_type") val fuelType: String? = null,
    @SerialName("odometer_km") val odometerKm: Int? = null,
    val battery: Int? = null,
    val ownership: String? = null,
    @SerialName("purchase_price_won") val purchasePriceWon: Int? = null,
    @SerialName("lease_limit_km") val leaseLimitKm: Int? = null,
    @SerialName("lease_over_fee_won") val leaseOverFeeWon: Int? = null,
    @SerialName("monthly_fee_won") val monthlyFeeWon: Int? = null,
    @SerialName("odometer_start_km") val odometerStartKm: Int? = null,
    @SerialName("contract_start") val contractStart: String? = null,
    @SerialName("contract_end") val contractEnd: String? = null,
)

/** 기록 추가 payload */
@Serializable
data class NewRecord(
    @SerialName("vehicle_id") val vehicleId: String,
    val kind: String,
    val title: String,
    @SerialName("occurred_at") val occurredAt: String,
    @SerialName("amount_won") val amountWon: Int? = null,
    @SerialName("distance_km") val distanceKm: Double? = null,
    @SerialName("odometer_km") val odometerKm: Int? = null,
    val location: String? = null,
    val tag: String? = null,
)

/** 기록 (iOS VaultRecord 대응, records 테이블) */
@Serializable
data class VaultRecord(
    val id: String = "",
    val kind: String = "fuel",
    val title: String = "",
    @SerialName("amount_won") val amountWon: Int? = null,
    @SerialName("occurred_at") val occurredAt: String = "",
    @SerialName("distance_km") val distanceKm: Double? = null,
    @SerialName("odometer_km") val odometerKm: Int? = null,
    val location: String? = null,
    val tag: String? = null,
) {
    /** 기기 시간대 기준 발생 시각. 서버는 timestamptz(+00:00)로 준다. */
    val occurredLocal: LocalDateTime? get() = parseOccurred(occurredAt)
}

/** "2026-07-06T10:51:00+00:00" 또는 오프셋 없는 값 → 기기 시간대의 LocalDateTime */
fun parseOccurred(s: String, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime? {
    if (s.isBlank()) return null
    runCatching { return OffsetDateTime.parse(s).atZoneSameInstant(zone).toLocalDateTime() }
    // Postgres는 "+00" 처럼 분 없는 오프셋을 줄 때가 있다
    runCatching { return OffsetDateTime.parse("$s:00").atZoneSameInstant(zone).toLocalDateTime() }
    return runCatching { LocalDateTime.parse(s.take(19)) }.getOrNull()
}

/** 월 지출 집계 (iOS MonthlySpend.aggregate) — 금액 없는 기록은 세지 않는다. */
data class MonthlySpend(val year: Int, val month: Int, val total: Int, val count: Int) {
    companion object {
        fun aggregate(records: List<VaultRecord>, now: LocalDate = LocalDate.now()): MonthlySpend {
            var total = 0
            var count = 0
            for (r in records) {
                val t = r.occurredLocal ?: continue
                if (t.year != now.year || t.monthValue != now.monthValue) continue
                count++
                val a = r.amountWon ?: continue
                if (a > 0) total += a
            }
            return MonthlySpend(now.year, now.monthValue, total, count)
        }
    }
}
