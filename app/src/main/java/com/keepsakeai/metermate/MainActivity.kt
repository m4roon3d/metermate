package com.keepsakeai.metermate

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.keepsakeai.metermate.core.Gemini
import com.keepsakeai.metermate.core.Look
import com.keepsakeai.metermate.core.LookTheme
import com.keepsakeai.metermate.core.Muted
import com.keepsakeai.metermate.core.Photos
import com.keepsakeai.metermate.ui.screens.AppliancesTab
import com.keepsakeai.metermate.ui.screens.BillDialog
import com.keepsakeai.metermate.ui.screens.BillsTab
import com.keepsakeai.metermate.ui.screens.MeterDock
import com.keepsakeai.metermate.ui.screens.SettingsTab
import com.keepsakeai.metermate.ui.screens.Tab
import com.keepsakeai.metermate.ui.screens.TodayTab
import com.keepsakeai.metermate.ui.screens.UsageTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MeterWatch.schedule(this)
        setContent { LookTheme(defaultPalette = "chai") { MeterApp() } }
    }
}

/** A reading waiting for you to check it: Gemini's value (or blank when typed) and its note. */
private data class Pending(
    val kwh: String, val note: String, val photo: String?, val at: Long = System.currentTimeMillis(),
    /** The meter's number as Gemini read it, to file the reading under the right meter. */
    val serial: String = "",
)

/** A bill waiting to be checked, with Gemini's note and the account number it read. */
private data class PendingBill(val bill: BillRecord, val note: String?, val account: String = "")

private enum class Shot { METER, BILL }

@Composable
private fun MeterApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = remember { MeterState(context, scope) }
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var needKey by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pending?>(null) }
    var bill by remember { mutableStateOf<PendingBill?>(null) }
    var shot by remember { mutableStateOf(Shot.METER) }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }

    fun readMeter(file: File) {
        val key = s.keys.gemini()?.first
        if (key == null) { pending = Pending("", "No Gemini key yet: type the kWh, or add a key in Settings.", file.path); return }
        busy = "Reading your meter…"
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) { Photos.jpeg(file) }
            val res = runCatching { MeterAi.readMeter(key, jpeg ?: ByteArray(0)) }
            busy = null
            res.onSuccess { pending = Pending(it.kwh?.let(MeterMath::fmt).orEmpty(), it.note.ifBlank { if (it.sure) "" else "Check the digits." }, file.path, serial = it.serial) }
                .onFailure { pending = Pending("", (it as? Gemini.Failed)?.message ?: "Couldn't read it. Type the kWh.", file.path) }
        }
    }

    fun readBill(photo: File?) {
        val key = s.keys.gemini()?.first
        if (photo == null) { error = "Couldn't open that photo."; return }
        val blank = BillRecord(System.currentTimeMillis(), System.currentTimeMillis(), 0.0, photo = photo.path)
        if (key == null) { bill = PendingBill(blank, "No Gemini key yet, so fill this in from the bill (or add a key in Settings)."); return }
        busy = "Reading your bill…"
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) { Photos.jpeg(photo, 2000) }
            val res = runCatching { MeterAi.readBill(key, jpeg ?: ByteArray(0)) }
            busy = null
            res.onSuccess { b ->
                bill = PendingBill(
                    blank.copy(
                        readingMillis = b.readingDate ?: blank.readingMillis, presentReading = b.presentReading ?: 0.0,
                        units = b.units ?: 0.0, energyCharges = b.energyCharges ?: 0.0, fixedCharges = b.fixedCharges ?: 0.0,
                        total = b.total ?: 0.0, freeUnits = b.freeUnits ?: 0,
                    ),
                    "Gemini read this from the photo. Check it against the bill, then save.", b.account,
                )
            }.onFailure { bill = PendingBill(blank, ((it as? Gemini.Failed)?.message ?: "Couldn't read the bill.") + " Fill it in yourself.") }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (!ok || f == null || f.length() == 0L) { f?.delete(); return@rememberLauncherForActivityResult }
        // Keep a phone-friendly copy (a full camera photo can be 5 MB or more), then read it.
        scope.launch {
            withContext(Dispatchers.IO) { Photos.jpeg(f, 2000)?.let { f.writeBytes(it) } }
            when (shot) {
                Shot.METER -> readMeter(f)
                Shot.BILL -> readBill(f)
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { readBill(withContext(Dispatchers.IO) { Photos.keep(context, uri, "bill") }) }
    }
    fun snap(kind: Shot) {
        if (s.keys.gemini() == null && kind == Shot.BILL) { needKey = true; return }
        shot = kind
        val (f, uri) = Photos.newCameraFile(context, if (kind == Shot.METER) "meter" else "bill")
        cameraFile = f
        camera.launch(uri)
    }

    BackHandler(enabled = tab != Tab.TODAY) { tab = Tab.TODAY }

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Crossfade(tab, label = "tab") { t ->
            when (t) {
                Tab.TODAY -> TodayTab(s, onSnap = { snap(Shot.METER) }, onType = { pending = Pending("", "", null) }, goTo = { tab = it })
                Tab.USAGE -> UsageTab(s)
                Tab.APPLIANCES -> AppliancesTab(s)
                Tab.BILLS -> BillsTab(
                    s, onScan = { snap(Shot.BILL) },
                    onPick = { if (s.keys.gemini() == null) needKey = true else picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onManual = { bill = PendingBill(BillRecord(System.currentTimeMillis(), System.currentTimeMillis(), 0.0), null) },
                )
                Tab.SETTINGS -> SettingsTab(s)
            }
        }
        MeterDock(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
    }

    busy?.let { msg ->
        AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp); Text(msg)
            }
        })
    }
    error?.let { e -> AlertDialog(onDismissRequest = { error = null }, confirmButton = { TextButton({ error = null }) { Text("OK") } }, text = { Text(e) }) }
    if (needKey) {
        AlertDialog(
            onDismissRequest = { needKey = false },
            title = { Text("Add your Gemini key first") },
            text = { Text("Gemini reads the bill photo. Add a free key in Settings, or type the bill in by hand.") },
            confirmButton = { TextButton({ needKey = false; tab = Tab.SETTINGS }) { Text("Go to Settings") } },
            dismissButton = { TextButton({ needKey = false; bill = PendingBill(BillRecord(System.currentTimeMillis(), System.currentTimeMillis(), 0.0), null) }) { Text("Type it in") } },
        )
    }
    bill?.let { p ->
        BillDialog(p.bill, p.note, s.meters, s.guessMeter(null, p.account).id, close = { bill = null }) { b, meterId ->
            s.addBill(b, meterId, p.account); bill = null; tab = Tab.TODAY
        }
    }
    pending?.let { p ->
        var text by remember(p) { mutableStateOf(p.kwh) }
        var meterId by remember(p) { mutableIntStateOf(s.guessMeter(p.serial, null).id) }
        val value = text.replace(",", "").toDoubleOrNull()
        val meterReadings = remember(meterId, s.readings) { MeterStore(context, meterId).readings() }
        val warning = value?.let { MeterMath.looksWrong(it, meterReadings, p.at) }
            ?.let { if (s.meters.size > 1) "$it Or is it another meter?" else "$it If you have more than one meter, add it in Settings." }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(if (p.photo != null) "Is this right?" else "Type the reading") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        text, { text = it }, label = { Text("kWh on the meter") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    if (p.note.isNotBlank()) Muted(p.note)
                    p.photo?.let { com.keepsakeai.metermate.ui.screens.PhotoThumb(it, size = 72.dp) {} }
                    com.keepsakeai.metermate.ui.screens.MeterChoice(s.meters, meterId) { meterId = it }
                    warning?.let { Text(it, color = Look.warn, style = MaterialTheme.typography.bodySmall) }
                    if (!MeterStore(context, meterId).plan.ready) Muted("No bill for this meter yet: it counts units from its first reading. Scan a bill in Bills to see rupees too.")
                }
            },
            confirmButton = {
                TextButton(enabled = value != null, onClick = { s.addReading(Reading(p.at, p.at, value!!, p.photo), meterId, p.serial); pending = null }) { Text("Save") }
            },
            dismissButton = { TextButton({ p.photo?.let { File(it).delete() }; pending = null }) { Text("Cancel") } },
        )
    }
}
