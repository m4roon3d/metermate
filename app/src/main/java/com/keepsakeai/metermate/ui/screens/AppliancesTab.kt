package com.keepsakeai.metermate.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.keepsakeai.metermate.Appliance
import com.keepsakeai.metermate.Insights
import com.keepsakeai.metermate.MeterState
import com.keepsakeai.metermate.core.Look
import com.keepsakeai.metermate.core.Muted
import com.keepsakeai.metermate.core.Panel
import com.keepsakeai.metermate.core.SectionTitle
import com.keepsakeai.metermate.ui.components.FillBar
import com.keepsakeai.metermate.ui.components.GlassButton
import com.keepsakeai.metermate.ui.components.GradientCard
import com.keepsakeai.metermate.ui.components.Pill
import com.keepsakeai.metermate.ui.theme.Flow
import com.keepsakeai.metermate.ui.theme.Gap
import com.keepsakeai.metermate.ui.theme.LocalFlow
import com.keepsakeai.metermate.ui.theme.Ts
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppliancesTab(s: MeterState) {
    val list = s.appliances
    val total = list.sumOf { Insights.monthlyUnits(it) }
    val c = s.cycle
    val meterMonth = if (c.perDay > 0) c.perDay * 30 else null
    var editing by remember { mutableStateOf<Appliance?>(null) }
    var adding by remember { mutableStateOf(false) }
    TabPage(if (s.meters.size > 1) "${s.meter.name.lowercase()} · what uses the power" else "what uses the power", "Appliances", trailing = {
        IconButton({ adding = true }) { Icon(Icons.Outlined.Add, "Add appliance", tint = Flow.Indigo) }
    }) {
        if (s.meters.size > 1) item { MeterSwitcher(s) }
        item {
            GradientCard(Flow.spendGradient, Modifier.fillMaxWidth(), glow = Flow.spendGlow) {
                Text("Your appliances add up to", color = Color.White.copy(alpha = 0.85f), fontSize = Ts.meta)
                Text("${total.roundToInt()} units a month", color = Color.White, fontSize = Ts.hero, fontWeight = FontWeight.Bold)
                val note = when {
                    list.isEmpty() -> "Add what you have, and how long it runs, to see where the units go."
                    meterMonth == null -> "Snap the meter a couple of times to compare this with what you really use."
                    else -> {
                        val pct = (total / meterMonth * 100).roundToInt()
                        "Your meter says about ${meterMonth.roundToInt()} a month, so this explains $pct%." +
                            if (pct < 80) " Something's missing or runs longer than you think." else if (pct > 120) " Some hours here are probably too high." else ""
                    }
                }
                Text(note, color = Color.White.copy(alpha = 0.85f), fontSize = Ts.meta, modifier = Modifier.padding(top = Gap.s))
            }
        }
        if (list.isEmpty()) {
            item { SectionTitle("Quick add") }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Gap.s), verticalArrangement = Arrangement.spacedBy(Gap.s)) {
                    Insights.presets.forEach { p ->
                        Pill(p.name, false, { s.saveAppliances(s.appliances + p.copy(id = System.nanoTime())) })
                    }
                }
            }
            item { Muted("Typical figures to start from. Tap one to add it, then set its hours to match your home.") }
            return@TabPage
        }
        item { SectionTitle("Biggest first") }
        items(list.sortedByDescending { Insights.monthlyUnits(it) }, key = { it.id }) { a ->
            ApplianceCard(a, total, s, onEdit = { editing = a })
        }
        item {
            GlassButton("Add an appliance", { adding = true }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Add)
        }
    }
    if (adding) AddApplianceDialog(close = { adding = false }) { s.saveAppliances(s.appliances + it.copy(id = System.nanoTime())); adding = false }
    editing?.let { a ->
        ApplianceDialog(a, title = "Edit ${a.name}", close = { editing = null }, delete = {
            s.saveAppliances(s.appliances.filterNot { it.id == a.id }); editing = null
        }) { upd -> s.saveAppliances(s.appliances.map { if (it.id == a.id) upd else it }); editing = null }
    }
}

@Composable
private fun ApplianceCard(a: Appliance, total: Double, s: MeterState, onEdit: () -> Unit) {
    val monthly = Insights.monthlyUnits(a)
    val share = if (total > 0) monthly / total else 0.0
    val plan = s.plan
    val month = if (s.cycle.projected > 0) s.cycle.projected else total
    Panel(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text((if (a.count > 1) "${a.count} × " else "") + a.name, fontSize = Ts.title, fontWeight = FontWeight.Bold)
                Muted("${a.watts} W · ${hours(a.hoursPerDay)} a day" + if (a.daysPerWeek < 7) " · ${a.daysPerWeek} days a week" else "")
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${units(monthly)}", fontSize = Ts.lead, fontWeight = FontWeight.Bold)
                Muted("units/month")
            }
        }
        Spacer(Modifier.height(Gap.s))
        FillBar(share.toFloat(), if (share > 0.3) Look.warn else Flow.Indigo)
        // Hours, right here, with what an hour less is worth.
        Row(Modifier.padding(top = Gap.s), verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = a.hoursPerDay.toFloat(), valueRange = 0f..24f, steps = 47,
                onValueChange = { v -> s.saveAppliances(s.appliances.map { if (it.id == a.id) it.copy(hoursPerDay = (v * 2).roundToInt() / 2.0) else it }) },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = Flow.Indigo, activeTrackColor = Flow.Indigo, inactiveTrackColor = LocalFlow.current.divider),
            )
        }
        val saves = Insights.hourLessSaves(a)
        if (saves > 0.5) {
            val rs = if (plan.ready) Insights.rupeesSaved(month, saves, plan) else 0.0
            Muted("An hour less a day saves ${units(saves)} units a month" + if (rs >= 1) ", about ${rupees(rs)} on your bill." else ".")
        }
    }
}

private fun hours(h: Double) = if (h == h.roundToInt().toDouble()) "${h.roundToInt()} h" else "%.1f h".format(h)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddApplianceDialog(close: () -> Unit, add: (Appliance) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    if (custom) {
        ApplianceDialog(Appliance(0, "", 100, 1.0), title = "Your own appliance", close = close, delete = null, save = add)
        return
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Add an appliance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Gap.s)) {
                Muted("Typical figures; adjust them after adding.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Gap.s), verticalArrangement = Arrangement.spacedBy(Gap.s)) {
                    Insights.presets.forEach { p -> Pill(p.name, false, { add(p) }) }
                }
            }
        },
        confirmButton = { TextButton({ custom = true }) { Text("Something else") } },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    )
}

@Composable
private fun ApplianceDialog(a: Appliance, title: String, close: () -> Unit, delete: (() -> Unit)?, save: (Appliance) -> Unit) {
    var name by remember { mutableStateOf(a.name) }
    var watts by remember { mutableStateOf(a.watts.toString()) }
    var hours by remember { mutableStateOf(com.keepsakeai.metermate.MeterMath.fmt(a.hoursPerDay)) }
    var count by remember { mutableStateOf(a.count.toString()) }
    var days by remember { mutableStateOf(a.daysPerWeek.toString()) }
    val ok = name.isNotBlank() && watts.toIntOrNull() != null && hours.toDoubleOrNull() != null
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Gap.s)) {
                DialogField("Name", name, KeyboardType.Text) { name = it }
                DialogField("Watts (on its label)", watts, KeyboardType.Number) { watts = it.filter(Char::isDigit).take(5) }
                DialogField("Hours a day", hours) { hours = it }
                Row(horizontalArrangement = Arrangement.spacedBy(Gap.s)) {
                    Box(Modifier.weight(1f)) { DialogField("How many", count, KeyboardType.Number) { count = it.filter(Char::isDigit).take(2) } }
                    Box(Modifier.weight(1f)) { DialogField("Days a week", days, KeyboardType.Number) { days = it.filter(Char::isDigit).take(1) } }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                save(a.copy(
                    name = name.trim(), watts = watts.toInt(), hoursPerDay = hours.toDouble().coerceIn(0.0, 24.0),
                    count = count.toIntOrNull()?.coerceIn(1, 50) ?: 1, daysPerWeek = days.toIntOrNull()?.coerceIn(1, 7) ?: 7,
                ))
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                delete?.let { TextButton(it) { Text("Remove", color = Look.bad) } }
                TextButton(close) { Text("Cancel") }
            }
        },
    )
}
