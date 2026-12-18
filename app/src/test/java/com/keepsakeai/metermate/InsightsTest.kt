package com.keepsakeai.metermate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class InsightsTest {
    private fun at(d: LocalDate, h: Int = 9) = d.atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val mon = LocalDate.of(2026, 12, 14)

    @Test fun spreadsAGapOverItsDays() {
        val days = Insights.perDay(listOf(Reading(1, at(mon), 1000.0), Reading(2, at(mon.plusDays(4)), 1020.0)))
        assertEquals(4, days.size)
        days.values.forEach { assertEquals(5.0, it, 0.001) }
    }

    @Test fun weekdaysAndWeekends() {
        val days = mapOf(mon to 4.0, mon.plusDays(1) to 6.0, mon.plusDays(5) to 10.0, mon.plusDays(6) to 12.0)
        val p = Insights.pattern(days)
        assertEquals(5.0, p.weekday!!, 0.001)
        assertEquals(11.0, p.weekend!!, 0.001)
        assertEquals(mon.plusDays(6), p.peakDay)
    }

    @Test fun applianceUnits() {
        // 1500 W for 4 h a day, 30 days = 180 units.
        assertEquals(180.0, Insights.monthlyUnits(Appliance(1, "AC", 1500, 4.0)), 0.001)
        // 500 W, 1 h, 3 days a week.
        assertEquals(500 * 1.0 * 3 / 7.0 * 30 / 1000, Insights.monthlyUnits(Appliance(2, "WM", 500, 1.0, daysPerWeek = 3)), 0.001)
        assertEquals(45.0, Insights.hourLessSaves(Appliance(1, "AC", 1500, 4.0)), 0.001)
    }

    @Test fun savingsCountTheFreeLimit() {
        val plan = Plan(ratePerUnit = 7.0, fixedPerMonth = 220.0, otherPerMonth = 30.0, freeUnits = 150, startMillis = 1, startReading = 0.0)
        // Dropping from 170 to 140 units makes the bill free.
        assertEquals(20 * 7.0 + 30.0, Insights.rupeesSaved(170.0, 30.0, plan), 0.001)
        // Dropping from 210 to 190 brings it back into the scheme.
        assertNotNull(Insights.rupeesSaved(210.0, 20.0, plan))
        assertEquals(210 * 7.0 + 250 - (40 * 7.0 + 30), Insights.rupeesSaved(210.0, 20.0, plan), 0.001)
    }
}
