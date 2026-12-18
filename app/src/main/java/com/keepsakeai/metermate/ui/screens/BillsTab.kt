package com.keepsakeai.metermate.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.keepsakeai.metermate.BillRecord
import com.keepsakeai.metermate.MeterMath
import com.keepsakeai.metermate.MeterState
import com.keepsakeai.metermate.core.Look
import com.keepsakeai.metermate.core.Muted
import com.keepsakeai.metermate.core.Panel
import com.keepsakeai.metermate.core.SectionTitle
import com.keepsakeai.metermate.ui.components.Badge
import com.keepsakeai.metermate.ui.components.GlassButton
import com.keepsakeai.metermate.ui.components.GradientButton
import com.keepsakeai.metermate.ui.theme.Flow
import com.keepsakeai.metermate.ui.theme.Gap
import com.keepsakeai.metermate.ui.theme.LocalFlow
import com.keepsakeai.metermate.ui.theme.Ts
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun BillsTab(s: MeterState, onScan: () -> Unit, onPick: () -> Unit, onManual: () -> Unit) {
    var confirmDelete by remember { mutableStateOf<BillRecord?>(null) }
    var viewing by remember { mutableStateOf<BillRecord?>(null) }
    val bills = s.bills
    TabPage(if (s.meters.size > 1) "${s.meter.name.lowercase()} · from BESCOM" else "from BESCOM", "Bills") {
        if (s.meters.size > 1) item { MeterSwitcher(s) }
        item {
            Panel {
                Text(if (bills.isEmpty()) "Start with your last bill" else "Got a new bill?", fontSize = Ts.lead, fontWeight = FontWeight.Bold)
                Muted("Gemini reads the meter reading, units, charges and your Gruha Jyothi free units. Each new bill starts a new cycle.")
                Spacer(Modifier.height(Gap.m))
                Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                    GradientButton("Scan bill", onScan, Modifier.weight(1f), icon = Icons.Outlined.CameraAlt)
                    GlassButton("Gallery", onPick, Modifier.weight(1f), icon = Icons.Outlined.PhotoLibrary)
                }
                TextButton(onManual, Modifier.align(Alignment.CenterHorizontally)) { Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(Gap.xs)); Text("Type it in instead") }
            }
        }
        if (bills.size >= 2) {
            item { SectionTitle("At a glance") }
            item {
                val paid = bills.filter { it.total > 0 }
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                    Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Average", "${units(bills.map { it.units }.average())} units") }
                    Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Highest", "${units(bills.maxOf { it.units })} units") }
                    Panel(Modifier.weight(1f).fillMaxHeight()) { Fact("Paid in all", if (paid.isEmpty()) "-" else rupees(paid.sumOf { it.total })) }
                }
            }
        }
        if (bills.isNotEmpty()) item { SectionTitle("Your bills") }
        items(bills, key = { it.id }) { b ->
            Panel(onClick = b.photo?.let { { viewing = b } }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    b.photo?.let { PhotoThumb(it, Modifier.padding(end = Gap.m)) { viewing = b } }
                    Column(Modifier.weight(1f)) {
                        Text(dateFmt.format(Date(b.readingMillis)), fontSize = Ts.title, fontWeight = FontWeight.Bold)
                        Muted("Reading ${MeterMath.fmt(b.presentReading)} kWh" + if (b.units > 0) " · ${units(b.units)} units" else "")
                    }
                    if (b.total > 0) Text(rupees(b.total), fontSize = Ts.lead, fontWeight = FontWeight.Bold)
                    else if (b.freeUnits > 0 && b.units > 0 && b.units <= b.freeUnits) Badge("Free", Look.good)
                    IconButton({ confirmDelete = b }) { Icon(Icons.Outlined.Delete, "Delete", tint = LocalFlow.current.muted) }
                }
                val details = listOfNotNull(
                    b.energyCharges.takeIf { it > 0 }?.let { "energy ${rupees(it)}" },
                    b.fixedCharges.takeIf { it > 0 }?.let { "fixed ${rupees(it)}" },
                    b.freeUnits.takeIf { it > 0 }?.let { "$it free units" },
                    if (b.units > 0 && b.energyCharges > 0) "₹%.2f a unit".format(b.energyCharges / b.units) else null,
                )
                if (details.isNotEmpty()) Muted(details.joinToString(" · "), Modifier.padding(top = Gap.xs))
            }
        }
    }
    viewing?.let { b -> b.photo?.let { PhotoViewer(it, "Bill · ${dateFmt.format(Date(b.readingMillis))}") { viewing = null } } }
    confirmDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            text = { Text("Delete the bill from ${dateFmt.format(Date(b.readingMillis))}? The cycle and readings stay as they are.") },
            confirmButton = { TextButton({ s.removeBill(b); confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Keep") } },
        )
    }
}

/** Check (or type in) a bill before keeping it. */
@Composable
fun BillDialog(
    start: BillRecord, note: String?, meters: List<com.keepsakeai.metermate.Meter>, meterId: Int,
    close: () -> Unit, save: (BillRecord, Int) -> Unit,
) {
    var meter by remember { mutableIntStateOf(meterId) }
    var viewing by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(if (start.presentReading > 0) MeterMath.fmt(start.presentReading) else "") }
    var date by remember { mutableStateOf(start.readingMillis) }
    var unitsTxt by remember { mutableStateOf(if (start.units > 0) MeterMath.fmt(start.units) else "") }
    var energy by remember { mutableStateOf(if (start.energyCharges > 0) MeterMath.fmt(start.energyCharges) else "") }
    var fixed by remember { mutableStateOf(if (start.fixedCharges > 0) MeterMath.fmt(start.fixedCharges) else "") }
    var total by remember { mutableStateOf(if (start.total > 0) MeterMath.fmt(start.total) else "") }
    var free by remember { mutableStateOf(if (start.freeUnits > 0) start.freeUnits.toString() else "") }
    var picking by remember { mutableStateOf(false) }
    fun num(t: String) = t.replace(",", "").replace("₹", "").trim().toDoubleOrNull()
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Check the bill") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Gap.s)) {
                note?.let { Muted(it) }
                start.photo?.let { PhotoThumb(it, size = 72.dp) { viewing = true } }
                MeterChoice(meters, meter) { meter = it }
                TextButton({ picking = true }) { Text("Reading date: ${dateFmt.format(Date(date))}") }
                val age = (System.currentTimeMillis() - date) / (24L * 3600 * 1000)
                if (age > 75 || age < -1) {
                    Text(
                        if (age < 0) "That date is in the future. Check it against the bill." else "That's ${age / 30} months ago. If this is your latest bill, check the date.",
                        color = Look.warn, fontSize = Ts.meta,
                    )
                }
                DialogField("Present meter reading (kWh)", reading) { reading = it }
                DialogField("Units billed", unitsTxt) { unitsTxt = it }
                DialogField("Energy charges ₹", energy) { energy = it }
                DialogField("Fixed charges ₹", fixed) { fixed = it }
                DialogField("Total payable ₹", total) { total = it }
                DialogField("Gruha Jyothi free units", free, KeyboardType.Number) { free = it.filter(Char::isDigit).take(3) }
            }
        },
        confirmButton = {
            TextButton(enabled = num(reading) != null, onClick = {
                save(start.copy(
                    readingMillis = date, presentReading = num(reading)!!, units = num(unitsTxt) ?: 0.0,
                    energyCharges = num(energy) ?: 0.0, fixedCharges = num(fixed) ?: 0.0, total = num(total) ?: 0.0,
                    freeUnits = free.toIntOrNull()?.coerceIn(0, MeterMath.SCHEME_CAP) ?: 0,
                ), meter)
            }) { Text("Save") }
        },
        dismissButton = { TextButton({ start.photo?.let { java.io.File(it).delete() }; close() }) { Text("Cancel") } },
    )
    if (viewing) start.photo?.let { PhotoViewer(it, "Bill") { viewing = false } }
    if (picking) PickDate(date, { picking = false }) { date = it; picking = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDate(initial: Long, close: () -> Unit, picked: (Long) -> Unit) {
    val zone = java.time.ZoneId.systemDefault()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = java.time.Instant.ofEpochMilli(initial).atZone(zone).toLocalDate()
            .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = close,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let {
                    picked(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
                } ?: close()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    ) { DatePicker(state) }
}
