package com.keepsakeai.metermate

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.keepsakeai.metermate.core.Keys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Everything the screens show, kept in step with what's saved on the phone. */
class MeterState(context: Context, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    val store = MeterStore(app)
    val keys = Keys(app)

    var plan by mutableStateOf(store.plan); private set
    var readings by mutableStateOf(store.readings()); private set
    var bills by mutableStateOf(store.bills()); private set
    var appliances by mutableStateOf(store.appliances()); private set
    var geminiKey by mutableStateOf(keys.ownGemini); private set
    var nudgeDays by mutableStateOf(store.nudgeDays); private set
    var limitAlerts by mutableStateOf(store.limitAlerts); private set

    val cycle get() = MeterMath.cycle(readings, plan, System.currentTimeMillis())

    private fun reload() {
        plan = store.plan; readings = store.readings(); bills = store.bills(); appliances = store.appliances()
        scope.launch(Dispatchers.IO) { MeterWatch.check(app) }
    }

    fun addReading(r: Reading) { store.add(r); reload() }
    fun removeReading(r: Reading) { store.remove(r.id); r.photo?.let { java.io.File(it).delete() }; reload() }
    fun addBill(b: BillRecord) { store.addBill(b); reload() }
    fun removeBill(b: BillRecord) { store.removeBill(b.id); reload() }
    fun savePlan(p: Plan) { store.plan = p; reload() }
    fun saveAppliances(list: List<Appliance>) { store.saveAppliances(list); appliances = store.appliances() }

    fun saveKey(k: String) { keys.ownGemini = k; geminiKey = keys.ownGemini }
    fun setNudge(days: Int) { store.nudgeDays = days; nudgeDays = days }
    fun setAlerts(on: Boolean) { store.limitAlerts = on; limitAlerts = on }

    fun clearAll() { store.clearAll(); reload(); nudgeDays = store.nudgeDays; limitAlerts = store.limitAlerts }

    /** Readings as CSV, for sharing. */
    fun csv(): String = buildString {
        appendLine("date,kwh")
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ENGLISH)
        readings.sortedBy { it.atMillis }.forEach { appendLine("${f.format(java.util.Date(it.atMillis))},${it.kwh}") }
    }
}
