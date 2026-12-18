package com.keepsakeai.metermate.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.keepsakeai.metermate.Cycle
import com.keepsakeai.metermate.DAY_MS
import com.keepsakeai.metermate.Insights
import com.keepsakeai.metermate.MeterMath
import com.keepsakeai.metermate.MeterState
import com.keepsakeai.metermate.Outlook
import com.keepsakeai.metermate.Plan
import com.keepsakeai.metermate.Reading
import com.keepsakeai.metermate.core.Look
import com.keepsakeai.metermate.core.Muted
import com.keepsakeai.metermate.core.Panel
import com.keepsakeai.metermate.core.SectionTitle
import com.keepsakeai.metermate.ui.components.FillBar
import com.keepsakeai.metermate.ui.components.GlassButton
import com.keepsakeai.metermate.ui.components.GradientButton
import com.keepsakeai.metermate.ui.components.GradientCard
import com.keepsakeai.metermate.ui.components.MiniBars
import com.keepsakeai.metermate.ui.theme.Flow
import com.keepsakeai.metermate.ui.theme.Gap
import com.keepsakeai.metermate.ui.theme.LocalFlow
import com.keepsakeai.metermate.ui.theme.Ts
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun TodayTab(s: MeterState, onSnap: () -> Unit, onType: () -> Unit, goTo: (Tab) -> Unit) {
    val plan = s.plan
    val c = s.cycle
    var open by remember { mutableStateOf<Reading?>(null) }
    var showAll by remember { mutableStateOf(false) }
    TabPage(
        if (c.startMillis > 0) "${if (s.meters.size > 1) s.meter.name.lowercase() + " · " else ""}cycle ${dayFmt.format(Date(c.startMillis))} to ${dayFmt.format(Date(c.endMillis))}"
        else if (s.meters.size > 1) s.meter.name.lowercase() else "your electricity",
        "Meter Mate",
    ) {
        if (s.meters.size > 1) item { MeterSwitcher(s) }
        if (!plan.started && s.readings.isEmpty()) {
            item { Welcome(hasKey = s.geminiKey.isNotBlank(), goTo = goTo) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                    GradientButton("Snap meter", onSnap, Modifier.weight(1f), icon = Icons.Outlined.CameraAlt)
                    GlassButton("Type it", onType, Modifier.weight(1f), icon = Icons.Outlined.Edit)
                }
            }
            return@TabPage
        }
        item { CycleCard(plan, c) }
        if (!plan.priced) {
            item {
                Panel(onClick = { goTo(Tab.BILLS) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Scan ${if (s.meters.size > 1) "${s.meter.name}'s" else "your"} last bill", fontSize = Ts.title, fontWeight = FontWeight.Bold)
                            Muted("Units are counted from the first reading. A bill adds the rupee estimate, your rate and Gruha Jyothi free units.")
                        }
                        Icon(Icons.Outlined.Receipt, "Bills", tint = Flow.Indigo, modifier = Modifier.padding(start = Gap.s))
                    }
                }
            }
        }
        if (c.rolled && plan.started) {
            item {
                Panel(onClick = { goTo(Tab.BILLS) }) {
                    Text("Counting from ${dayFmt.format(Date(c.startMillis))}", fontSize = Ts.title, fontWeight = FontWeight.Bold)
                    Muted("Your last bill here is from ${dateFmt.format(Date(plan.startMillis))}, so this cycle is worked out from it. Scan your latest bill to line it up exactly.")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                GradientButton("Snap meter", onSnap, Modifier.weight(1f), icon = Icons.Outlined.CameraAlt)
                GlassButton("Type it", onType, Modifier.weight(1f), icon = Icons.Outlined.Edit)
            }
        }
        item { QuickFacts(s, c) }
        item { Tip(s, c) }
        val recent = Insights.perDay(s.readings).entries.toList().takeLast(7)
        if (recent.size >= 2) {
            item { SectionTitle("Last ${recent.size} days") }
            item {
                Panel {
                    MiniBars(recent.map { it.value.toFloat() }, Flow.Indigo, Modifier.fillMaxWidth(), height = 56.dp)
                    Row(Modifier.fillMaxWidth().padding(top = Gap.s)) {
                        recent.forEach { Text(it.key.dayOfWeek.name.take(1), Modifier.weight(1f), fontSize = Ts.caption, color = LocalFlow.current.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    }
                    Muted("Average ${units(recent.sumOf { it.value } / recent.size)} units a day", Modifier.padding(top = Gap.s))
                }
            }
        }
        item { SectionTitle("Recent readings") }
        if (s.readings.isEmpty()) item { Muted("Snap the meter every few days. The estimate gets sharper with each reading.") }
        items(s.readings.reversed().let { if (showAll) it else it.take(6) }, key = { it.id }) { r ->
            Panel(onClick = { open = r }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    r.photo?.let { PhotoThumb(it, Modifier.padding(end = Gap.m)) { open = r } }
                    Column(Modifier.weight(1f)) {
                        Text("${MeterMath.fmt(r.kwh)} kWh", fontSize = Ts.title, fontWeight = FontWeight.Bold)
                        Muted(dateFmt.format(Date(r.atMillis)) + (if (r.atMillis == plan.startMillis) " · bill reading" else "") + (if (r.photo != null) " · photo" else ""))
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = LocalFlow.current.muted)
                }
            }
        }
        if (s.readings.size > 6) item { TextButton({ showAll = !showAll }) { Text(if (showAll) "Show fewer" else "Show all ${s.readings.size} readings", color = Flow.Indigo) } }
    }
    open?.let { r -> ReadingDialog(s, r) { open = null } }
}

/** One reading: its photo, which meter it's on (move it if it's the wrong one), and delete. */
@Composable
private fun ReadingDialog(s: MeterState, r: Reading, close: () -> Unit) {
    var viewing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("${MeterMath.fmt(r.kwh)} kWh") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Gap.m)) {
                Muted(dateFmt.format(Date(r.atMillis)) + if (r.atMillis == s.plan.startMillis) " · the bill's reading" else "")
                if (r.photo != null) {
                    coil.compose.AsyncImage(
                        model = java.io.File(r.photo), contentDescription = "Meter photo",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(220.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .clickable { viewing = true },
                    )
                    Muted("Tap the photo to zoom in.")
                } else Muted("Typed in, so there's no photo.")
                if (s.meters.size > 1) {
                    MeterChoice(s.meters, s.meterId) { to -> if (to != s.meterId) { s.moveReading(r, to); close() } }
                    Muted("Tap another meter to move this reading there.")
                }
            }
        },
        confirmButton = { TextButton(close) { Text("Done") } },
        dismissButton = { TextButton({ confirm = true }) { Text("Delete", color = Look.bad) } },
    )
    if (viewing && r.photo != null) PhotoViewer(r.photo, "${MeterMath.fmt(r.kwh)} kWh · ${dateFmt.format(Date(r.atMillis))}") { viewing = false }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            text = { Text("Delete the ${MeterMath.fmt(r.kwh)} kWh reading from ${dateFmt.format(Date(r.atMillis))}?") },
            confirmButton = { TextButton({ s.removeReading(r); confirm = false; close() }) { Text("Delete", color = Look.bad) } },
            dismissButton = { TextButton({ confirm = false }) { Text("Keep") } },
        )
    }
}

/** First run: three steps to a working estimate. */
@Composable
private fun Welcome(hasKey: Boolean, goTo: (Tab) -> Unit) = Column {
    GradientCard(Flow.spendGradient, Modifier.fillMaxWidth(), glow = Flow.spendGlow) {
        Text("Know your bill before it comes", color = Color.White, fontSize = Ts.heading, fontWeight = FontWeight.Bold)
        Text(
            "Snap the meter every few days and Meter Mate tells you where the bill is heading, and how to keep it free.",
            color = Color.White.copy(alpha = 0.85f), fontSize = Ts.body, modifier = Modifier.padding(top = Gap.s),
        )
    }
    Spacer(Modifier.height(Gap.m))
    Step(1, "Add your Gemini key", "It reads meter and bill photos. Free from Google AI Studio.", done = hasKey, icon = Icons.Outlined.Key, action = "Settings") { goTo(Tab.SETTINGS) }
    Spacer(Modifier.height(Gap.m))
    Step(2, "Scan your last bill", "Sets the starting reading, your rate and Gruha Jyothi free units.", done = false, icon = Icons.Outlined.Receipt, action = "Bills") { goTo(Tab.BILLS) }
    Spacer(Modifier.height(Gap.m))
    Step(3, "Snap the meter", "Every few days. That's it.", done = false, icon = Icons.Outlined.CameraAlt, action = null) {}
}

@Composable
private fun Step(n: Int, title: String, body: String, done: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, action: String?, onClick: () -> Unit) {
    Panel(onClick = if (action != null) onClick else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).background(if (done) Look.good.copy(alpha = 0.18f) else Flow.Indigo.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
                Text(if (done) "✓" else "$n", color = if (done) Look.good else Flow.Indigo, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(Gap.m))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = Ts.title, fontWeight = FontWeight.Bold)
                Muted(body)
            }
            Spacer(Modifier.width(Gap.s))
            Icon(icon, action, tint = if (action != null && !done) Flow.Indigo else LocalFlow.current.muted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun CycleCard(plan: Plan, c: Cycle) {
    if (c.outlook == Outlook.NO_DATA) {
        Panel {
            Text("No reading this cycle yet", fontSize = Ts.lead, fontWeight = FontWeight.Bold)
            Muted("Snap the meter to see where this bill is heading.")
        }
        return
    }
    val (label, tone) = when (c.outlook) {
        Outlook.FREE -> "On track for a free bill" to Look.good
        Outlook.CLOSE -> "Close to your free limit" to Look.warn
        Outlook.OVER_FREE -> "Over your free units" to Look.warn
        Outlook.LOSES_SCHEME -> "Past 200: whole bill payable" to Look.bad
        else -> "This cycle" to Color.White
    }
    val soft = Color.White.copy(alpha = 0.8f)
    GradientCard(Flow.spendGradient, Modifier.fillMaxWidth(), glow = Flow.spendGlow) {
        Row(
            Modifier.background(Color.White.copy(alpha = 0.18f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(tone, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(MeterMath.fmt(c.unitsSoFar.roundToInt().toDouble()), color = Color.White, style = MaterialTheme.typography.displayLarge)
            Text("  units so far · ${c.daysGone.roundToInt()} days in", color = soft, fontSize = Ts.meta, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (plan.inScheme) {
            Spacer(Modifier.height(12.dp))
            FillBar((c.unitsSoFar / plan.freeUnits).toFloat().coerceIn(0f, 1f), Color.White)
            Text("${plan.freeUnits} free units under Gruha Jyothi", color = soft, fontSize = Ts.meta, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            HeroStat("Heading for", "${c.projected.roundToInt()} units", Modifier.weight(1f))
            HeroStat("Bill estimate", if (plan.priced) rupees(c.estimate) else "needs a bill", Modifier.weight(1f))
            HeroStat("Per day", "%.1f".format(c.perDay), Modifier.weight(1f))
        }
        c.budgetPerDay?.let {
            Spacer(Modifier.height(12.dp))
            Text("Keep to %.1f units a day for the next %d days to stay free.".format(it, c.daysLeft.roundToInt()), color = soft, fontSize = Ts.meta)
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = Ts.meta)
        Text(value, color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun QuickFacts(s: MeterState, c: Cycle) {
    val last = s.readings.maxOfOrNull { it.atMillis }
    val left = ((c.endMillis - System.currentTimeMillis()) / DAY_MS).toInt().coerceAtLeast(0)
    val inCycle = s.readings.count { it.atMillis >= s.plan.startMillis }
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
        Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Last reading", last?.let { ago(it) } ?: "none") }
        Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Bill day", if (left == 0) "today" else "in $left days") }
        Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Readings", "$inCycle this cycle") }
    }
}

/** One useful thing to do now, from the cycle and your appliances. */
@Composable
private fun Tip(s: MeterState, c: Cycle) {
    val plan = s.plan
    val top = s.appliances.maxByOrNull { Insights.monthlyUnits(it) }
    val text = when {
        c.outlook == Outlook.NO_DATA -> return
        c.outlook in setOf(Outlook.OVER_FREE, Outlook.LOSES_SCHEME) && top != null -> {
            val saves = Insights.hourLessSaves(top)
            "${top.name} is your biggest user. One hour less a day saves about ${units(saves)} units, ${rupees(Insights.rupeesSaved(c.projected, saves, plan))} on this bill."
        }
        c.outlook == Outlook.LOSES_SCHEME -> "You're heading past 200 units, where the whole bill becomes payable. Add your appliances to see where to cut."
        c.outlook == Outlook.CLOSE -> "Close to the free limit. ${c.budgetPerDay?.let { "%.1f".format(it) } ?: "A little"} units a day keeps the bill at zero."
        s.appliances.isEmpty() -> "Add your appliances to see what's using the most power, and what an hour less of each would save."
        else -> return
    }
    Panel {
        Row(verticalAlignment = Alignment.Top) {
            Text("💡", fontSize = Ts.lead)
            Spacer(Modifier.width(Gap.m))
            Text(text, fontSize = Ts.body, color = LocalFlow.current.soft)
        }
    }
}
