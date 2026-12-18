package com.keepsakeai.metermate

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

/** A bill, scanned or typed in. Each one starts a bill cycle from its meter reading. */
data class BillRecord(
    val id: Long,
    val readingMillis: Long,
    val presentReading: Double,
    val units: Double = 0.0,
    val energyCharges: Double = 0.0,
    val fixedCharges: Double = 0.0,
    val total: Double = 0.0,
    val freeUnits: Int = 0,
    /** The bill photo, kept on the phone, when it was scanned. */
    val photo: String? = null,
)

/** Something at home that uses power. [hoursPerDay] on the days it's used; [daysPerWeek] of 7. */
data class Appliance(
    val id: Long,
    val name: String,
    val watts: Int,
    val hoursPerDay: Double,
    val count: Int = 1,
    val daysPerWeek: Int = 7,
)

/** Pure sums behind the Usage, Appliances and Bills tabs. Unit-tested. */
object Insights {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /**
     * Units used on each calendar day, spreading each gap between two readings evenly over the days it covers
     * (a reading is a running total, so that's the best a few photos a week can say).
     */
    fun perDay(readings: List<Reading>): Map<LocalDate, Double> {
        val out = sortedMapOf<LocalDate, Double>()
        readings.sortedBy { it.atMillis }.zipWithNext().forEach { (a, b) ->
            val days = (b.atMillis - a.atMillis).toDouble() / DAY_MS
            if (days < 0.25) return@forEach
            val rate = max(0.0, (b.kwh - a.kwh) / days)
            var d = day(a.atMillis)
            val end = day(b.atMillis)
            if (d == end) { out[d] = (out[d] ?: 0.0) + rate * days; return@forEach }
            while (d.isBefore(end)) { out[d] = (out[d] ?: 0.0) + rate; d = d.plusDays(1) }
        }
        return out
    }

    data class Pattern(val weekday: Double?, val weekend: Double?, val peakDay: LocalDate?, val peakUnits: Double, val days: Int)

    fun pattern(perDay: Map<LocalDate, Double>, since: LocalDate? = null): Pattern {
        val days = perDay.filterKeys { since == null || !it.isBefore(since) }
        fun avg(xs: Collection<Double>) = if (xs.isEmpty()) null else xs.sum() / xs.size
        val weekend = days.filterKeys { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }
        val weekday = days - weekend.keys
        val peak = days.maxByOrNull { it.value }
        return Pattern(avg(weekday.values), avg(weekend.values), peak?.key, peak?.value ?: 0.0, days.size)
    }

    /** Units a month for an appliance, using a 30-day month. */
    fun monthlyUnits(a: Appliance): Double =
        a.watts * a.count * a.hoursPerDay * (a.daysPerWeek.coerceIn(0, 7) / 7.0) * 30 / 1000.0

    /** Units a month saved by using [a] one hour less on the days it's used. */
    fun hourLessSaves(a: Appliance): Double =
        if (a.hoursPerDay <= 0) 0.0 else monthlyUnits(a) - monthlyUnits(a.copy(hoursPerDay = max(0.0, a.hoursPerDay - 1)))

    /** What [savedUnits] a month is worth on [plan], when the month would otherwise come to [monthUnits]. */
    fun rupeesSaved(monthUnits: Double, savedUnits: Double, plan: Plan): Double =
        max(0.0, MeterMath.bill(monthUnits, plan) - MeterMath.bill(max(0.0, monthUnits - savedUnits), plan))

    /** Typical Indian household appliances to start from. Rough figures: edit them to match yours. */
    val presets = listOf(
        Appliance(0, "Ceiling fan", 70, 10.0, count = 3),
        Appliance(0, "LED lights", 10, 6.0, count = 6),
        Appliance(0, "Refrigerator", 45, 24.0),
        Appliance(0, "Split AC (1.5 ton)", 1500, 4.0),
        Appliance(0, "Geyser", 2000, 0.5),
        Appliance(0, "TV", 100, 4.0),
        Appliance(0, "Washing machine", 500, 1.0, daysPerWeek = 3),
        Appliance(0, "Water pump", 750, 0.5),
        Appliance(0, "Wi-Fi router", 10, 24.0),
        Appliance(0, "Laptop", 60, 6.0),
        Appliance(0, "Induction cooktop", 1800, 0.5),
        Appliance(0, "Microwave", 1200, 0.2),
        Appliance(0, "Mixer grinder", 500, 0.2),
        Appliance(0, "Iron", 1000, 0.3, daysPerWeek = 3),
        Appliance(0, "Air cooler", 200, 6.0),
        Appliance(0, "Water purifier", 40, 2.0),
    )

    /** Units per day for each bill, for the bill history chart. */
    fun billPerDay(bills: List<BillRecord>, cycleDays: Int): List<Pair<BillRecord, Double>> =
        bills.sortedBy { it.readingMillis }.map { it to if (it.units > 0) it.units / cycleDays else 0.0 }
}
