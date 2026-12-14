package com.cnkim74.wheelet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LeaseProjectionTest {
    private fun car(odo: Int, start: Int = 0, limit: Int = 40_000) = Vehicle(
        id = "v", name = "렌트카", ownership = "rent", odometerKm = odo, odometerStartKm = start,
        leaseLimitKm = limit, contractStart = "2025-01-01", contractEnd = "2027-01-01",
    )

    @Test fun needsContractDates() {
        assertNull(car(1_000).copy(contractEnd = null).leaseProjection(LocalDate.of(2026, 1, 1)))
        assertNull(car(1_000, limit = 0).leaseProjection(LocalDate.of(2026, 1, 1)))
    }

    @Test fun onTrackAtHalfway() {
        // 730일 계약, 365일 경과, 18,000km → 만료 예상 36,000km (여유 4,000)
        val p = car(18_000).leaseProjection(LocalDate.of(2026, 1, 1))!!
        assertEquals(730, p.totalDays)
        assertEquals(365, p.elapsedDays)
        assertEquals(36_000, p.projectedTotalKm)
        assertEquals(-4_000, p.overageKm)
        assertEquals(LeaseProjection.GuideLevel.ON_TRACK, p.guideLevel)
        assertEquals(listOf("지금 속도를 유지하면 약정 안에 들어와요."), p.guideSteps(hasFee = false))
        assertNull(p.monthlyReductionKm)
    }

    @Test fun overPaceWithFee() {
        // 365일에 25,000km → 만료 예상 50,000km (초과 10,000 = 약정의 25% → OVER)
        val p = car(25_000).leaseProjection(LocalDate.of(2026, 1, 1))!!
        assertEquals(10_000, p.overageKm)
        assertEquals(LeaseProjection.GuideLevel.OVER, p.guideLevel)
        assertTrue(p.isOverPace)
        assertEquals(41, p.targetDailyKm)                       // 15,000 / 365 = 41.09 → 내림
        assertEquals(1_000_000, p.estimatedOverFeeWon(100))
        val steps = p.guideSteps(hasFee = true)
        assertTrue(steps.last().startsWith("렌트사·리스사"))
        assertTrue(steps.none { it.startsWith("계약서에서") })
    }

    @Test fun exceeded() {
        val p = car(41_000).leaseProjection(LocalDate.of(2026, 6, 1))!!
        assertEquals(LeaseProjection.GuideLevel.EXCEEDED, p.guideLevel)
        assertNull(p.targetDailyKm)
        assertTrue(p.guideSteps(false).first().startsWith("약정거리를 이미 넘었어요"))
    }

    @Test fun drivenUsesStartOdometer() {
        assertEquals(5_000, car(65_000, start = 60_000).leaseDriven)
    }
}
