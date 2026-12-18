package com.keepsakeai.metermate.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.keepsakeai.metermate.BuildConfig
import androidx.compose.material.icons.outlined.Add
import com.keepsakeai.metermate.MeterMath
import com.keepsakeai.metermate.MeterState
import com.keepsakeai.metermate.core.Gemini
import com.keepsakeai.metermate.core.LabeledField
import com.keepsakeai.metermate.core.Look
import com.keepsakeai.metermate.core.LookPicker
import com.keepsakeai.metermate.core.Muted
import com.keepsakeai.metermate.core.Panel
import com.keepsakeai.metermate.core.SectionTitle
import com.keepsakeai.metermate.ui.components.Badge
import com.keepsakeai.metermate.ui.components.GlassButton
import com.keepsakeai.metermate.ui.components.GlassField
import com.keepsakeai.metermate.ui.components.GlassToggle
import com.keepsakeai.metermate.ui.components.GradientButton
import com.keepsakeai.metermate.ui.components.Pill
import com.keepsakeai.metermate.ui.theme.Flow
import com.keepsakeai.metermate.ui.theme.Gap
import com.keepsakeai.metermate.ui.theme.LocalFlow
import com.keepsakeai.metermate.ui.theme.Ts
import kotlinx.coroutines.launch
import java.util.Date

@Composable
fun SettingsTab(s: MeterState) {
    TabPage("meter mate", "Settings") {
        item { SectionTitle("Gemini API key") }
        item { KeyCard(s) }
        item { SectionTitle("Meters") }
        item { MetersCard(s) }
        item { SectionTitle(if (s.meters.size > 1) "Bill and tariff · ${s.meter.name}" else "Bill and tariff") }
        if (s.meters.size > 1) item { MeterSwitcher(s) }
        item { TariffCard(s) }
        item { SectionTitle("Reminders") }
        item { RemindersCard(s) }
        item { SectionTitle("Look") }
        item { Panel { LookPicker() } }
        item { SectionTitle("Your data") }
        item { DataCard(s) }
        item {
            Muted(
                "Meter Mate ${BuildConfig.VERSION_NAME}. Everything stays on this phone. A photo goes to Gemini only when you ask it to read one.",
                Modifier.padding(horizontal = Gap.xs, vertical = Gap.m),
            )
        }
    }
}

@Composable
private fun KeyCard(s: MeterState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(s.geminiKey) { mutableStateOf(s.geminiKey) }
    var show by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val saved = s.geminiKey.isNotBlank()
    val changed = text.trim() != s.geminiKey
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Reads meter and bill photos", fontSize = Ts.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (saved) Badge("Saved", Look.good) else Badge("Not set", Look.warn)
        }
        Muted("Get a free key from Google AI Studio, paste it here and tap Save. It's kept encrypted on this phone.", Modifier.padding(top = Gap.xs))
        Spacer(Modifier.height(Gap.m))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassField(
                text, { text = it; result = null }, placeholder = "Paste your key", modifier = Modifier.weight(1f),
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            IconButton({ show = !show }) {
                Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (show) "Hide" else "Show", tint = LocalFlow.current.muted)
            }
        }
        Spacer(Modifier.height(Gap.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
            GradientButton(
                if (!changed && saved) "Saved" else "Save key",
                { s.saveKey(text.trim()); result = null }, Modifier.weight(1f),
                enabled = changed && text.isNotBlank(), icon = if (!changed && saved) Icons.Outlined.Check else null,
            )
            GlassButton(if (testing) "Testing…" else "Test", {
                if (testing || text.isBlank()) return@GlassButton
                testing = true
                scope.launch {
                    val err = Gemini.check(text.trim())
                    testing = false
                    result = if (err == null) true to "It works." + if (changed) " Tap Save to keep it." else "" else false to err
                }
            }, Modifier.weight(1f))
        }
        result?.let { (ok, msg) -> Muted(msg, Modifier.padding(top = Gap.s), color = if (ok) Look.good else Look.bad) }
        Row(Modifier.padding(top = Gap.s), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) } }) {
                Text("Get a key", color = Flow.Indigo)
            }
            Spacer(Modifier.weight(1f))
            if (saved) TextButton({ s.saveKey(""); text = ""; result = null }) { Text("Remove key", color = Look.bad) }
        }
    }
}

@Composable
private fun TariffCard(s: MeterState) {
    val plan = s.plan
    fun f(x: Double) = if (x == 0.0) "" else MeterMath.fmt(x)
    var rate by remember(plan) { mutableStateOf(if (plan.ratePerUnit > 0) "%.2f".format(plan.ratePerUnit) else "") }
    var fixed by remember(plan) { mutableStateOf(f(plan.fixedPerMonth)) }
    var other by remember(plan) { mutableStateOf(f(plan.otherPerMonth)) }
    var free by remember(plan) { mutableStateOf(if (plan.freeUnits > 0) plan.freeUnits.toString() else "") }
    var cycle by remember(plan) { mutableStateOf(plan.cycleDays.toString()) }
    val next = plan.copy(
        ratePerUnit = rate.toDoubleOrNull() ?: plan.ratePerUnit, fixedPerMonth = fixed.toDoubleOrNull() ?: 0.0,
        otherPerMonth = other.toDoubleOrNull() ?: 0.0, freeUnits = free.toIntOrNull()?.coerceIn(0, MeterMath.SCHEME_CAP) ?: 0,
        cycleDays = cycle.toIntOrNull()?.coerceIn(20, 70) ?: plan.cycleDays,
    )
    // Compare what's typed with what's saved as text, so float rounding doesn't make an unchanged form look edited.
    val saved = listOf(
        if (plan.ratePerUnit > 0) "%.2f".format(plan.ratePerUnit) else "", f(plan.fixedPerMonth), f(plan.otherPerMonth),
        if (plan.freeUnits > 0) plan.freeUnits.toString() else "", plan.cycleDays.toString(),
    )
    val changed = listOf(rate, fixed, other, free, cycle) != saved
    Panel {
        Muted(
            if (plan.startMillis > 0) "This cycle started at ${MeterMath.fmt(plan.startReading)} kWh on ${dateFmt.format(Date(plan.startMillis))}, from your latest bill. Scanning a bill fills these in; change them here if needed."
            else "Scan your last bill in Bills to fill these in, or type them from the bill.",
        )
        Spacer(Modifier.height(Gap.m))
        Column(verticalArrangement = Arrangement.spacedBy(Gap.m)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                LabeledField("Rate per unit ₹", rate, Modifier.weight(1f), keyboard = KeyboardType.Decimal) { rate = it }
                LabeledField("Free units", free, Modifier.weight(1f), keyboard = KeyboardType.Number) { free = it.filter(Char::isDigit).take(3) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                LabeledField("Fixed charges ₹", fixed, Modifier.weight(1f), keyboard = KeyboardType.Decimal) { fixed = it }
                LabeledField("Tax and other ₹", other, Modifier.weight(1f), keyboard = KeyboardType.Decimal) { other = it }
            }
            LabeledField("Days in a bill cycle", cycle, keyboard = KeyboardType.Number) { cycle = it.filter(Char::isDigit).take(2) }
            GradientButton(
                if (changed) "Save" else "Saved", { s.savePlan(next) }, Modifier.fillMaxWidth(),
                enabled = changed && next.ratePerUnit > 0, icon = if (changed) null else Icons.Outlined.Check,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemindersCard(s: MeterState) {
    Panel {
        Text("Nudge me to snap the meter", fontSize = Ts.title, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Gap.s))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Gap.s), verticalArrangement = Arrangement.spacedBy(Gap.s)) {
            listOf(0 to "Off", 2 to "2 days", 3 to "3 days", 5 to "5 days", 7 to "Week").forEach { (d, label) ->
                Pill(label, s.nudgeDays == d, { s.setNudge(d) })
            }
        }
        Muted("After this long without a reading.", Modifier.padding(top = Gap.xs))
        GlassToggle("Warn me when the bill goes past the free limit", s.limitAlerts, { s.setAlerts(!s.limitAlerts) }, Modifier.fillMaxWidth().padding(top = Gap.m))
    }
}

@Composable
private fun DataCard(s: MeterState) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    Panel {
        Muted(if (s.meters.size > 1) "${s.meters.size} meters on this phone. Export covers all of them." else "${s.readings.size} readings, ${s.bills.size} bills and ${s.appliances.size} appliances on this phone.")
        Spacer(Modifier.height(Gap.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
            GlassButton("Export readings", {
                val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_SUBJECT, "Meter readings")
                    .putExtra(Intent.EXTRA_TEXT, s.csv())
                runCatching { context.startActivity(Intent.createChooser(send, "Share readings")) }
            }, Modifier.weight(1f))
            GlassButton("Delete all", { confirm = true }, Modifier.weight(1f))
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete everything?") },
            text = { Text("Every meter, reading, bill, photo, appliance and setting goes, and can't be brought back. Your Gemini key and look stay.") },
            confirmButton = { TextButton({ s.clearAll(); confirm = false }) { Text("Delete", color = Look.bad) } },
            dismissButton = { TextButton({ confirm = false }) { Text("Keep") } },
        )
    }
}

/** Your meters: add one for each connection you track (home, upstairs, a shop), rename or remove them. */
@Composable
private fun MetersCard(s: MeterState) {
    var editing by remember { mutableStateOf<com.keepsakeai.metermate.Meter?>(null) }
    var adding by remember { mutableStateOf(false) }
    Panel {
        Muted("Each meter keeps its own readings, bills, tariff and appliances. Meter Mate learns each meter's number from photos and bills, and files new ones under the right meter.")
        s.meters.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(top = Gap.m), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.name, fontSize = Ts.title, fontWeight = FontWeight.Bold)
                    val ids = listOfNotNull(m.serial.takeIf { it.isNotBlank() }?.let { "meter $it" }, m.account.takeIf { it.isNotBlank() }?.let { "account $it" })
                    Muted(ids.joinToString(" · ").ifBlank { "Number not known yet" })
                }
                if (m.id == s.meterId && s.meters.size > 1) Badge("Showing", Flow.Indigo)
                TextButton({ editing = m }) { Text("Edit", color = Flow.Indigo) }
            }
        }
        Spacer(Modifier.height(Gap.m))
        GlassButton("Add a meter", { adding = true }, Modifier.fillMaxWidth(), icon = androidx.compose.material.icons.Icons.Outlined.Add)
    }
    if (adding) MeterDialog(null, canRemove = false, close = { adding = false }, remove = {}) { name, serial, account ->
        val m = s.addMeter(name); s.updateMeter(m.copy(serial = serial, account = account)); adding = false
    }
    editing?.let { m ->
        MeterDialog(m, canRemove = s.meters.size > 1, close = { editing = null }, remove = { s.removeMeter(m); editing = null }) { name, serial, account ->
            s.updateMeter(m.copy(name = name.ifBlank { m.name }, serial = serial, account = account)); editing = null
        }
    }
}

@Composable
private fun MeterDialog(
    m: com.keepsakeai.metermate.Meter?, canRemove: Boolean, close: () -> Unit, remove: () -> Unit,
    save: (name: String, serial: String, account: String) -> Unit,
) {
    var name by remember { mutableStateOf(m?.name ?: "") }
    var serial by remember { mutableStateOf(m?.serial ?: "") }
    var account by remember { mutableStateOf(m?.account ?: "") }
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (m == null) "Add a meter" else "Edit ${m.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Gap.s)) {
                DialogField("Name, e.g. Upstairs or Shop", name, KeyboardType.Text) { name = it }
                DialogField("Meter number (optional)", serial, KeyboardType.Text) { serial = it.trim() }
                DialogField("Account ID or RR number (optional)", account, KeyboardType.Text) { account = it.trim() }
                Muted("Leave the numbers blank and they'll be filled in from the first photo or bill.")
                if (m != null && canRemove) TextButton({ confirm = true }) { Text("Remove this meter", color = Look.bad) }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { save(name.trim(), serial, account) }) { Text("Save") } },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    )
    if (confirm && m != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Remove ${m.name}?") },
            text = { Text("Its readings, bills, photos, tariff and appliances go too, and can't be brought back.") },
            confirmButton = { TextButton({ confirm = false; remove() }) { Text("Remove", color = Look.bad) } },
            dismissButton = { TextButton({ confirm = false }) { Text("Keep") } },
        )
    }
}
