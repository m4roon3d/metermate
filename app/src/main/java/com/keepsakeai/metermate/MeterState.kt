package com.keepsakeai.metermate

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.keepsakeai.metermate.core.Keys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Everything the screens show, kept in step with what's saved on the phone. The screens show one meter at a
 * time ([meter]); each meter keeps its own readings, bills, tariff and appliances.
 */
class MeterState(context: Context, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val registry = Meters(app)
    /** Reminder settings and the like live with the first meter's file. */
    private val settings = MeterStore(app)
    val keys = Keys(app)

    var meters by mutableStateOf(registry.all()); private set
    var meterId by mutableStateOf(registry.selected); private set
    val meter: Meter get() = meters.firstOrNull { it.id == meterId } ?: meters.first()
    var store = MeterStore(app, meterId); private set

    var plan by mutableStateOf(store.plan); private set
    var readings by mutableStateOf(store.readings()); private set
    var bills by mutableStateOf(store.bills()); private set
    var appliances by mutableStateOf(store.appliances()); private set
    var geminiKey by mutableStateOf(keys.ownGemini); private set
    var nudgeDays by mutableStateOf(settings.nudgeDays); private set
    var limitAlerts by mutableStateOf(settings.limitAlerts); private set

    val cycle get() = MeterMath.cycle(readings, plan, System.currentTimeMillis())

    private fun reload() {
        meters = registry.all()
        if (meters.none { it.id == meterId }) meterId = meters.first().id
        store = MeterStore(app, meterId)
        plan = store.plan; readings = store.readings(); bills = store.bills(); appliances = store.appliances()
        scope.launch(Dispatchers.IO) { MeterWatch.check(app) }
    }

    fun select(id: Int) { registry.selected = id; meterId = id; reload() }
    fun addMeter(name: String): Meter { val m = registry.add(name); select(m.id); return m }
    fun updateMeter(m: Meter) { registry.update(m); reload() }
    fun removeMeter(m: Meter) { registry.remove(m.id); reload() }

    /** The meter a photo or bill most likely belongs to: matched by its number, else the one on screen. */
    fun guessMeter(serial: String?, account: String?): Meter = registry.match(serial, account) ?: meter

    fun addReading(r: Reading, meterId: Int = this.meterId, serial: String = "") {
        MeterStore(app, meterId).add(r)
        learn(meterId, serial = serial)
        if (meterId != this.meterId) select(meterId) else reload()
    }
    fun removeReading(r: Reading) { store.remove(r.id); r.photo?.let { java.io.File(it).delete() }; reload() }
    fun moveReading(r: Reading, to: Int) {
        if (to == meterId) return
        store.remove(r.id); MeterStore(app, to).add(r); reload()
    }

    fun addBill(b: BillRecord, meterId: Int = this.meterId, account: String = "") {
        MeterStore(app, meterId).addBill(b)
        learn(meterId, account = account)
        if (meterId != this.meterId) select(meterId) else reload()
    }
    fun removeBill(b: BillRecord) { store.removeBill(b.id); reload() }
    fun savePlan(p: Plan) { store.plan = p; reload() }
    fun saveAppliances(list: List<Appliance>) { store.saveAppliances(list); appliances = store.appliances() }

    /** Remembers a meter's serial or account number the first time Gemini reads one, so the next photo finds it. */
    private fun learn(meterId: Int, serial: String = "", account: String = "") {
        val m = registry.all().firstOrNull { it.id == meterId } ?: return
        val upd = m.copy(
            serial = m.serial.ifBlank { serial.trim() },
            account = m.account.ifBlank { account.trim() },
        )
        if (upd != m) registry.update(upd)
    }

    fun saveKey(k: String) { keys.ownGemini = k; geminiKey = keys.ownGemini }
    fun setNudge(days: Int) { settings.nudgeDays = days; nudgeDays = days }
    fun setAlerts(on: Boolean) { settings.limitAlerts = on; limitAlerts = on }

    /** Forgets every meter's readings, bills, appliances and tariff (the look and Gemini key stay). */
    fun clearAll() {
        meters.filter { it.id != 1 }.forEach { registry.remove(it.id) }
        MeterStore(app, 1).clearAll()
        registry.update(Meter(1, "Home"))
        select(1)
        nudgeDays = settings.nudgeDays; limitAlerts = settings.limitAlerts
    }

    /** Every meter's readings as CSV, for sharing. */
    fun csv(): String = buildString {
        appendLine("meter,date,kwh")
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ENGLISH)
        meters.forEach { m ->
            MeterStore(app, m.id).readings().sortedBy { it.atMillis }
                .forEach { appendLine("\"${m.name}\",${f.format(java.util.Date(it.atMillis))},${it.kwh}") }
        }
    }
}
