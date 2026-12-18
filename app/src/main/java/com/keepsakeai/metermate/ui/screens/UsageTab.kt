package com.keepsakeai.metermate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keepsakeai.metermate.Insights
import com.keepsakeai.metermate.MeterState
import com.keepsakeai.metermate.core.Look
import com.keepsakeai.metermate.core.Muted
import com.keepsakeai.metermate.core.Panel
import com.keepsakeai.metermate.core.SectionTitle
import com.keepsakeai.metermate.ui.theme.Flow
import com.keepsakeai.metermate.ui.theme.Gap
import com.keepsakeai.metermate.ui.theme.LocalFlow
import com.keepsakeai.metermate.ui.theme.Ts
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun UsageTab(s: MeterState) {
    val plan = s.plan
    val perDay = Insights.perDay(s.readings)
    val start = Insights.day(plan.startMillis)
    val thisCycle = perDay.filterKeys { !it.isBefore(start) }
    val pattern = Insights.pattern(perDay, LocalDate.now().minusDays(35))
    val freePace = if (plan.inScheme) plan.freeUnits / plan.cycleDays.toDouble() else null
    TabPage(if (s.meters.size > 1) "${s.meter.name.lowercase()} · where the units go" else "where the units go", "Usage") {
        if (s.meters.size > 1) item { MeterSwitcher(s) }
        if (perDay.isEmpty()) {
            item {
                Panel {
                    Text("Not enough readings yet", fontSize = Ts.lead, fontWeight = FontWeight.Bold)
                    Muted("Two readings a few days apart, and this fills in with your daily use, weekday and weekend patterns, and peak days.")
                }
            }
            return@TabPage
        }
        item {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Weekdays", pattern.weekday?.let { "${units(it)}/day" } ?: "-") }
                Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Weekends", pattern.weekend?.let { "${units(it)}/day" } ?: "-") }
                Panel(Modifier.weight(1f).fillMaxHeight()) {
                    Fact("Peak day", pattern.peakDay?.let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}" } ?: "-")
                    if (pattern.peakDay != null) Muted("${units(pattern.peakUnits)} units")
                }
            }
        }
        val wd = pattern.weekday; val we = pattern.weekend
        if (wd != null && we != null && wd > 0) {
            item {
                val diff = ((we - wd) / wd * 100).roundToInt()
                Muted(
                    when {
                        diff >= 10 -> "Weekends use $diff% more than weekdays: more time at home."
                        diff <= -10 -> "Weekdays use ${-diff}% more than weekends."
                        else -> "Weekdays and weekends are about the same."
                    },
                    Modifier.padding(horizontal = Gap.xs),
                )
            }
        }
        if (thisCycle.size >= 2) {
            item { SectionTitle("This cycle, day by day") }
            item {
                Panel {
                    val days = thisCycle.entries.toList().takeLast(31)
                    Bars(days.map { it.value }, line = freePace, labels = days.mapIndexed { i, e -> if (i % 5 == 0) "${e.key.dayOfMonth}" else "" })
                    if (freePace != null) Dot(Flow.Amber, "The dashed line is ${"%.1f".format(freePace)} units a day: the pace that keeps the bill free.")
                }
            }
        }
        item { SectionTitle("Last 5 weeks") }
        item { Panel { Heatmap(perDay) } }
        val history = Insights.billPerDay(s.bills.take(6), plan.cycleDays)
        if (history.isNotEmpty()) {
            item { SectionTitle("Bill to bill") }
            item {
                Panel {
                    val now = s.cycle
                    val values = history.map { it.first.units } + now.projected
                    Bars(
                        values, line = if (plan.inScheme) plan.freeUnits.toDouble() else null, highlightLast = true,
                        labels = history.map { dayFmt.format(Date(it.first.readingMillis)) } + "now",
                    )
                    Dot(Flow.Indigo.copy(alpha = 0.45f), "The last bar is where this cycle is heading.")
                    val prev = history.lastOrNull()?.first
                    if (prev != null && prev.units > 0) {
                        val change = ((now.projected - prev.units) / prev.units * 100).roundToInt()
                        Muted(
                            if (change >= 0) "Heading for $change% more than your last bill (${units(prev.units)} units)."
                            else "Heading for ${-change}% less than your last bill (${units(prev.units)} units).",
                            Modifier.padding(top = Gap.xs),
                        )
                    }
                }
            }
        }
    }
}

/** Five weeks of days, Monday first; darker means more units. */
@Composable
private fun Heatmap(perDay: Map<LocalDate, Double>) {
    val today = LocalDate.now()
    val firstMonday = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks(4)
    val max = perDay.filterKeys { !it.isBefore(firstMonday) }.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val c = LocalFlow.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.forEach { d ->
                Text(d.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), Modifier.weight(1f), fontSize = Ts.caption, color = c.muted, textAlign = TextAlign.Center)
            }
        }
        repeat(5) { w ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { d ->
                    val date = firstMonday.plusDays((w * 7 + d).toLong())
                    val v = perDay[date]
                    val color = when {
                        date.isAfter(today) -> c.divider.copy(alpha = 0.3f)
                        v == null -> c.divider
                        else -> Flow.Indigo.copy(alpha = (0.18f + 0.82f * (v / max).toFloat()).coerceIn(0.18f, 1f))
                    }
                    Box(Modifier.weight(1f).aspectRatio(1f).background(color, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        if (date == today) Text("•", color = Look.warn, fontSize = Ts.meta)
                    }
                }
            }
        }
        Muted("Grey days have no reading around them yet.")
    }
}
