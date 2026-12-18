package com.keepsakeai.metermate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Readings and the bill plan, on the phone only. */
class MeterStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("meter", Context.MODE_PRIVATE)

    fun readings(): List<Reading> = runCatching {
        val a = JSONArray(prefs.getString("readings", "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Reading(o.getLong("id"), o.getLong("at"), o.getDouble("kwh"), o.optString("photo").ifBlank { null })
        }.sortedBy { it.atMillis }
    }.getOrDefault(emptyList())

    private fun saveReadings(list: List<Reading>) {
        val a = JSONArray()
        // A year of readings is plenty for the chart and the sums.
        list.sortedBy { it.atMillis }.takeLast(400).forEach {
            a.put(JSONObject().put("id", it.id).put("at", it.atMillis).put("kwh", it.kwh).put("photo", it.photo ?: ""))
        }
        prefs.edit().putString("readings", a.toString()).apply()
    }

    fun add(r: Reading) = saveReadings(readings().filterNot { it.id == r.id } + r)
    fun remove(id: Long) = saveReadings(readings().filterNot { it.id == id })

    var plan: Plan
        get() = Plan(
            startReading = prefs.getFloat("startReading", 0f).toDouble(),
            startMillis = prefs.getLong("startMillis", 0L),
            cycleDays = prefs.getInt("cycleDays", 30),
            ratePerUnit = prefs.getFloat("rate", 0f).toDouble(),
            fixedPerMonth = prefs.getFloat("fixed", 0f).toDouble(),
            otherPerMonth = prefs.getFloat("other", 0f).toDouble(),
            freeUnits = prefs.getInt("free", 0),
        )
        set(p) {
            prefs.edit()
                .putFloat("startReading", p.startReading.toFloat()).putLong("startMillis", p.startMillis)
                .putInt("cycleDays", p.cycleDays).putFloat("rate", p.ratePerUnit.toFloat())
                .putFloat("fixed", p.fixedPerMonth.toFloat()).putFloat("other", p.otherPerMonth.toFloat())
                .putInt("free", p.freeUnits).apply()
        }

    /** Starts a new cycle from a bill: its reading becomes the baseline. Older readings stay for the chart. */
    fun newCycle(reading: Double, atMillis: Long) {
        plan = plan.copy(startReading = reading, startMillis = atMillis)
        add(Reading(atMillis, atMillis, reading))
    }

    /** One-time flags, e.g. "warned:<cycle>:<outlook>". */
    fun firstTime(key: String): Boolean {
        if (prefs.getBoolean("once:$key", false)) return false
        prefs.edit().putBoolean("once:$key", true).apply()
        return true
    }

    // ── Bills ─────────────────────────────────────────────────────────────────────────

    fun bills(): List<BillRecord> = runCatching {
        val a = JSONArray(prefs.getString("bills", "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            BillRecord(
                o.getLong("id"), o.getLong("at"), o.getDouble("reading"), o.optDouble("units", 0.0),
                o.optDouble("energy", 0.0), o.optDouble("fixed", 0.0), o.optDouble("total", 0.0), o.optInt("free", 0),
            )
        }.sortedByDescending { it.readingMillis }
    }.getOrDefault(emptyList())

    private fun saveBills(list: List<BillRecord>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("at", it.readingMillis).put("reading", it.presentReading).put("units", it.units)
                .put("energy", it.energyCharges).put("fixed", it.fixedCharges).put("total", it.total).put("free", it.freeUnits))
        }
        prefs.edit().putString("bills", a.toString()).apply()
    }

    /**
     * Keeps a bill. If it's the newest, it starts the current cycle from its reading and updates the tariff:
     * rate from energy charges per unit, fixed charges, the rest of the total as other charges, and free units.
     */
    fun addBill(b: BillRecord) {
        saveBills(bills().filterNot { it.id == b.id } + b)
        if (b.readingMillis >= plan.startMillis) {
            var p = plan
            if (b.units > 0 && b.energyCharges > 0) p = p.copy(ratePerUnit = b.energyCharges / b.units)
            if (b.fixedCharges > 0) p = p.copy(fixedPerMonth = b.fixedCharges)
            val rest = b.total - b.energyCharges - b.fixedCharges
            if (b.total > 0 && b.energyCharges > 0 && rest > 0) p = p.copy(otherPerMonth = rest)
            if (b.freeUnits > 0) p = p.copy(freeUnits = b.freeUnits)
            plan = p
            newCycle(b.presentReading, b.readingMillis)
        }
    }

    fun removeBill(id: Long) = saveBills(bills().filterNot { it.id == id })

    // ── Appliances ────────────────────────────────────────────────────────────────────

    fun appliances(): List<Appliance> = runCatching {
        val a = JSONArray(prefs.getString("appliances", "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Appliance(o.getLong("id"), o.getString("name"), o.getInt("watts"), o.getDouble("hours"), o.optInt("count", 1), o.optInt("days", 7))
        }
    }.getOrDefault(emptyList())

    fun saveAppliances(list: List<Appliance>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("watts", it.watts).put("hours", it.hoursPerDay)
                .put("count", it.count).put("days", it.daysPerWeek))
        }
        prefs.edit().putString("appliances", a.toString()).apply()
    }

    // ── Reminders ─────────────────────────────────────────────────────────────────────

    /** Nudge to snap the meter after this many days without a reading; 0 = never. */
    var nudgeDays: Int
        get() = prefs.getInt("nudgeDays", 3)
        set(v) { prefs.edit().putInt("nudgeDays", v).apply() }

    var limitAlerts: Boolean
        get() = prefs.getBoolean("limitAlerts", true)
        set(v) { prefs.edit().putBoolean("limitAlerts", v).apply() }

    /** Forgets every reading, bill, appliance and setting (the look and Gemini key are kept elsewhere). */
    fun clearAll() = prefs.edit().clear().apply()
}
