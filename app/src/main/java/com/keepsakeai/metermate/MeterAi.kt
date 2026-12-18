package com.keepsakeai.metermate

import com.keepsakeai.metermate.core.Gemini
import java.time.LocalDate
import java.time.ZoneId

/** Gemini reads the meter or the bill. */
object MeterAi {
    data class MeterRead(val kwh: Double?, val sure: Boolean, val note: String, val serial: String)

    data class BillRead(
        val readingDate: Long?, val presentReading: Double?, val units: Double?,
        val energyCharges: Double?, val fixedCharges: Double?, val total: Double?, val freeUnits: Int?, val account: String,
    )

    private const val METER_PROMPT = """This is a photo of an electricity meter in India (often BESCOM, Bengaluru).
Read the CUMULATIVE ENERGY register in kWh: the running total labelled kWh, KWH, "Cum kWh" or "Import kWh".
Ignore kVAh, kW or MD (maximum demand), voltage, current, power factor, date and time, and don't mistake the meter's serial number for the reading.
On a dial or drum meter, read all the digits left to right; on a digital meter the screen may be showing another value.
Also read the meter's serial number if it's printed on it (often "Sl. No." or "Meter No."), else "".
Answer JSON only: {"kwh": number or null, "confidence": "high" | "medium" | "low", "note": "one short sentence, e.g. what the screen shows if it isn't kWh", "serial": string}"""

    private const val BILL_PROMPT = """This is an electricity bill from India (likely BESCOM). Dates on Indian bills are written day first (DD-MM-YYYY or DD/MM/YYYY).
Read it and answer JSON only:
{"reading_date": "YYYY-MM-DD" (the date of the PRESENT meter reading) or null,
 "present_reading": number (present / current meter reading, kWh) or null,
 "units": number (units consumed this bill) or null,
 "energy_charges": number (rupees, energy charges before any subsidy) or null,
 "fixed_charges": number (rupees) or null,
 "total": number (net amount payable) or null,
 "free_units": number (Gruha Jyothi / GJ eligible or entitled free units, if shown) or null,
 "account": string (Account ID, RR number or Connection ID) or ""}"""

    suspend fun readMeter(key: String, jpeg: ByteArray): MeterRead {
        val o = Gemini.readPhoto(key, METER_PROMPT, jpeg)
        val kwh = o.optDouble("kwh").takeIf { !it.isNaN() && it >= 0 }
        return MeterRead(kwh, o.optString("confidence") == "high", o.optString("note"), o.optString("serial").takeIf { it != "null" }.orEmpty())
    }

    suspend fun readBill(key: String, jpeg: ByteArray): BillRead {
        val o = Gemini.readPhoto(key, BILL_PROMPT, jpeg)
        fun num(k: String) = o.optDouble(k).takeIf { !it.isNaN() && it >= 0 }
        val date = o.optString("reading_date").takeIf { it.length == 10 }?.let {
            runCatching { LocalDate.parse(it).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
        }
        return BillRead(date, num("present_reading"), num("units"), num("energy_charges"), num("fixed_charges"), num("total"), num("free_units")?.toInt(), o.optString("account").takeIf { it != "null" }.orEmpty())
    }
}
