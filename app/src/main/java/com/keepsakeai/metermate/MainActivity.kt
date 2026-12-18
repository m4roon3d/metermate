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
private data class Pending(val kwh: String, val note: String, val photo: String?, val at: Long = System.currentTimeMillis())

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
    var bill by remember { mutableStateOf<Pair<BillRecord, String?>?>(null) }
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
            res.onSuccess { pending = Pending(it.kwh?.let(MeterMath::fmt).orEmpty(), it.note.ifBlank { if (it.sure) "" else "Check the digits." }, file.path) }
                .onFailure { pending = Pending("", (it as? Gemini.Failed)?.message ?: "Couldn't read it. Type the kWh.", file.path) }
        }
    }

    fun readBill(jpeg: ByteArray?) {
        val key = s.keys.gemini()?.first
        val blank = BillRecord(System.currentTimeMillis(), System.currentTimeMillis(), 0.0)
        if (jpeg == null) { error = "Couldn't open that photo."; return }
        if (key == null) { bill = blank to "No Gemini key yet, so fill this in from the bill (or add a key in Settings)."; return }
        busy = "Reading your bill…"
        scope.launch {
            val res = runCatching { MeterAi.readBill(key, jpeg) }
            busy = null
            res.onSuccess { b ->
                bill = blank.copy(
                    readingMillis = b.readingDate ?: blank.readingMillis, presentReading = b.presentReading ?: 0.0,
                    units = b.units ?: 0.0, energyCharges = b.energyCharges ?: 0.0, fixedCharges = b.fixedCharges ?: 0.0,
                    total = b.total ?: 0.0, freeUnits = b.freeUnits ?: 0,
                ) to "Gemini read this from the photo. Check it against the bill, then save."
            }.onFailure { bill = blank to ((it as? Gemini.Failed)?.message ?: "Couldn't read the bill.") + " Fill it in yourself." }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (!ok || f == null || f.length() == 0L) { f?.delete(); return@rememberLauncherForActivityResult }
        when (shot) {
            Shot.METER -> readMeter(f)
            Shot.BILL -> scope.launch { val j = withContext(Dispatchers.IO) { Photos.jpeg(f, 2000) }; f.delete(); readBill(j) }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { readBill(withContext(Dispatchers.IO) { Photos.jpeg(context, uri, 2000) }) }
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
                    onManual = { bill = BillRecord(System.currentTimeMillis(), System.currentTimeMillis(), 0.0) to null },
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
            dismissButton = { TextButton({ needKey = false; bill = BillRecord(System.currentTimeMillis(), System.currentTimeMillis(), 0.0) to null }) { Text("Type it in") } },
        )
    }
    bill?.let { (b, note) ->
        BillDialog(b, note, close = { bill = null }) { s.addBill(it); bill = null; tab = Tab.TODAY }
    }
    pending?.let { p ->
        var text by remember(p) { mutableStateOf(p.kwh) }
        val value = text.replace(",", "").toDoubleOrNull()
        val warning = value?.let { MeterMath.looksWrong(it, s.readings, p.at) }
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
                    warning?.let { Text(it, color = Look.warn, style = MaterialTheme.typography.bodySmall) }
                    if (!s.plan.ready) Muted("Scan your last bill in Bills first, so this reading has a cycle to count from.")
                }
            },
            confirmButton = {
                TextButton(enabled = value != null, onClick = { s.addReading(Reading(p.at, p.at, value!!, p.photo)); pending = null }) { Text("Save") }
            },
            dismissButton = { TextButton({ p.photo?.let { File(it).delete() }; pending = null }) { Text("Cancel") } },
        )
    }
}
