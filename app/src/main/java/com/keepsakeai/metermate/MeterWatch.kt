package com.keepsakeai.metermate

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Meter Mate's own warnings and nudges. Nothing is shared with any other app. */
object MeterWatch {
    private const val CHANNEL = "meter"

    /** The warning for this cycle, or null when all's well. */
    fun warning(c: Cycle, plan: Plan): String? {
        val p = c.projected.roundToInt()
        return when (c.outlook) {
            Outlook.LOSES_SCHEME -> "Heading for $p units, past 200. The whole bill becomes payable"
            Outlook.OVER_FREE -> "Heading for $p units, over your ${plan.freeUnits} free"
            Outlook.CLOSE -> "$p of ${plan.freeUnits} free units by bill day, keep to ${c.budgetPerDay?.let { "%.1f".format(it) } ?: "-"} a day"
            else -> null
        }
    }

    /** After every reading or plan change: warn once per cycle, per meter, when a bill goes past the free limit. */
    fun check(context: Context) {
        // Reminder settings live with the first meter's file.
        if (!MeterStore(context).limitAlerts) return
        val meters = Meters(context).all()
        meters.forEachIndexed { i, m ->
            val store = MeterStore(context, m.id)
            val plan = store.plan
            val c = MeterMath.cycle(store.readings(), plan, System.currentTimeMillis())
            val text = warning(c, plan) ?: return@forEachIndexed
            if (c.outlook in setOf(Outlook.OVER_FREE, Outlook.LOSES_SCHEME) && store.firstTime("warned:${c.startMillis}:${c.outlook}")) {
                val title = if (meters.size > 1) "${m.name}: over the free limit" else "Electricity over the free limit"
                notify(context, 100 + i, title, text)
            }
        }
    }

    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "meter_nudge", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<NudgeWorker>(1, TimeUnit.DAYS).build(),
        )
    }

    fun notify(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Meter reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_meter).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }
}

/** Daily: a nudge for each meter with no reading for a while, and the over-limit check. */
class NudgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val every = MeterStore(applicationContext).nudgeDays
        val meters = Meters(applicationContext).all()
        meters.forEachIndexed { i, m ->
            val store = MeterStore(applicationContext, m.id)
            if (store.readings().isEmpty()) return@forEachIndexed
            val last = store.readings().maxOfOrNull { it.atMillis } ?: 0L
            val days = (System.currentTimeMillis() - last) / DAY_MS
            if (every > 0 && days >= every && store.firstTime("nudge:${last / DAY_MS}")) {
                val title = if (meters.size > 1) "Snap the ${m.name} meter" else "Snap your meter"
                MeterWatch.notify(applicationContext, 1 + i, title, "It's been $days days. One photo keeps the bill estimate sharp.")
            }
        }
        MeterWatch.check(applicationContext)
        return Result.success()
    }
}
