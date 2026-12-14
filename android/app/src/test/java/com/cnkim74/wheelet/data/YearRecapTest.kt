package com.cnkim74.wheelet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** iOS scripts/test_year_recap.sh와 같은 규칙을 안드로이드 이식본에서 확인한다. */
class YearRecapTest {
    private val ev = Vehicle(id = "v", name = "Model 3", fuelType = "전기차", odometerKm = 0)
    private fun rec(kind: String, at: String, won: Int? = null, odo: Int? = null, km: Double? = null,
                    title: String = "", location: String? = null, tag: String? = null) =
        VaultRecord(id = at, kind = kind, title = title, amountWon = won, occurredAt = at,
            odometerKm = odo, distanceKm = km, location = location, tag = tag)

    private val asOf = LocalDateTime.of(2026, 12, 14, 12, 0)

    @Test fun totalsMatchBreakdownAndSkipOtherYears() {
        val r = YearRecap.make(2026, ev, listOf(
            rec("charge", "2026-01-05T10:00:00", 10_000),
            rec("fuel", "2026-03-05T10:00:00", 50_000),
            rec("maintenance", "2026-03-20T10:00:00", 120_000),
            rec("drive", "2026-05-01T10:00:00", 18_400),          // 통행료 → 기타
            rec("charge", "2025-12-31T23:00:00", 99_999),         // 지난해 → 제외
            rec("charge", "2026-12-20T10:00:00", 77_777),         // 계산 시점 이후 → 제외
            rec("drive", "2026-06-01T10:00:00"),                  // 금액 없음
        ), asOf)
        assertEquals(5, r.recordCount)
        assertEquals(4, r.spendRecordCount)
        assertEquals(198_400, r.totalSpend)
        assertEquals(r.totalSpend, r.spendBreakdown.sumOf { it.second })
        assertEquals(4, r.spendBreakdown.size)
        assertEquals(3 to 170_000, r.topMonth)
        assertEquals(10_000, r.monthlySpend[0])
    }

    @Test fun emptyYear() {
        val r = YearRecap.make(2026, ev, emptyList(), asOf)
        assertTrue(r.isEmpty)
        assertNull(r.topMonth)
        assertNull(r.distance)
        assertNull(r.costPerKm)
    }

    @Test fun distanceFromOdometerAndCostPerKm() {
        val v = ev.copy(odometerKm = 12_000)
        val r = YearRecap.make(2026, v, listOf(
            rec("charge", "2026-02-01T10:00:00", 20_000, odo = 10_000),
            rec("charge", "2026-06-01T10:00:00", 30_000),
            rec("charge", "2026-01-10T10:00:00", 5_000),          // 기준일 이전 지출 → km당 비용에서 제외
        ), asOf)
        val d = r.distance!!
        assertEquals(2_000, d.km)
        assertTrue(d.basis is YearRecap.DistanceBasis.Odometer)
        assertEquals(25, r.costPerKm)                              // 50,000 / 2,000
    }

    @Test fun shortDistanceHasNoCostPerKm() {
        val v = ev.copy(odometerKm = 10_050)
        val r = YearRecap.make(2026, v, listOf(rec("charge", "2026-02-01T10:00:00", 20_000, odo = 10_000)), asOf)
        assertEquals(50, r.distance!!.km)
        assertNull(r.costPerKm)
    }

    @Test fun driveRecordsFallbackHasNoCostPerKm() {
        val r = YearRecap.make(2026, ev, listOf(
            rec("drive", "2026-02-01T10:00:00", km = 120.4),
            rec("drive", "2026-02-02T10:00:00", 3_000, km = 80.0),
        ), asOf)
        assertEquals(200, r.distance!!.km)
        assertEquals(YearRecap.DistanceBasis.DriveRecords, r.distance!!.basis)
        assertNull(r.costPerKm)
    }

    @Test fun chargeMix() {
        val r = YearRecap.make(2026, ev, listOf(
            rec("charge", "2026-02-01T10:00:00", title = "슈퍼차저 충전"),
            rec("charge", "2026-02-02T10:00:00", title = "충전", tag = "tesla-import"),
            rec("charge", "2026-02-03T10:00:00", title = "완속충전"),
            rec("charge", "2026-02-04T10:00:00", title = "급속충전"),
        ), asOf)
        val mix = r.chargeMix!!
        assertEquals(2, mix.supercharger); assertEquals(1, mix.slow); assertEquals(1, mix.other)
        assertEquals(50, mix.percent(mix.supercharger))
    }

    @Test fun chargeMixNullWithoutClassified() {
        val r = YearRecap.make(2026, ev, listOf(rec("charge", "2026-02-04T10:00:00", title = "급속충전")), asOf)
        assertNull(r.chargeMix)
    }

    @Test fun pastYearCoversWholeYear() {
        val r = YearRecap.make(2025, ev, listOf(rec("fuel", "2025-12-31T22:00:00", 1_000)), asOf)
        assertEquals(1, r.recordCount)
        assertEquals(LocalDateTime.of(2025, 12, 31, 23, 59, 59), r.periodEnd)
    }

    @Test fun featuredYearAndSeason() {
        assertEquals(2025, YearRecap.featuredYear(LocalDate.of(2026, 1, 10)))
        assertEquals(2026, YearRecap.featuredYear(LocalDate.of(2026, 12, 14)))
        assertTrue(YearRecap.isSeason(LocalDate.of(2026, 12, 1)))
        assertTrue(!YearRecap.isSeason(LocalDate.of(2026, 6, 1)))
    }

    @Test fun utcTimestampsUseDeviceZone() {
        // 2026-12-31T16:00Z = 2027-01-01 01:00 KST → 서울 기준으로는 2027년
        val t = parseOccurred("2026-12-31T16:00:00+00:00", java.time.ZoneId.of("Asia/Seoul"))
        assertEquals(LocalDateTime.of(2027, 1, 1, 1, 0), t)
        val t2 = parseOccurred("2026-07-06T10:51:00+00", java.time.ZoneId.of("Asia/Seoul"))
        assertEquals(LocalDateTime.of(2026, 7, 6, 19, 51), t2)
    }
}
