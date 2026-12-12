package com.majidkabir.stromplus.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.majidkabir.stromplus.MainActivity
import com.majidkabir.stromplus.R
import com.majidkabir.stromplus.core.Plan
import com.majidkabir.stromplus.core.Time
import com.majidkabir.stromplus.ui.Format
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** A notification when a planned run should start. Kept until it fires or is cancelled. */
object Reminders {
    private const val CHANNEL = "plans"
    private const val TITLE = "\u0000title"
    private const val TEXT = "\u0000text"
    private val _pending = MutableStateFlow<Map<String, Instant>>(emptyMap())
    /** Appliance id → when its reminder goes off. */
    val pending: StateFlow<Map<String, Instant>> = _pending

    private fun prefs(c: Context) = c.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val now = Instant.now()
        _pending.value = prefs(context).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to Instant.ofEpochSecond(it) } }
            .filter { it.second.isAfter(now) }.toMap()
    }

    fun canNotify(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Title and text use the phone's language, so they are made now. */
    fun remind(context: Context, plan: Plan, name: String): Boolean {
        if (!canNotify(context)) return false
        val at = Time.instant(plan.start)
        val title = context.getString(R.string.reminder_title, name)
        val text = context.getString(
            R.string.reminder_text, Format.duration(plan.appliance.minutes), Format.perKWh(plan.averagePrice), Format.kr(plan.saving),
        )
        set(context, plan.appliance.id, at, title, text)
        // Title and text are kept too, so the reminder can be set again after the phone restarts.
        prefs(context).edit().putLong(plan.appliance.id, at.epochSecond)
            .putString(plan.appliance.id + TITLE, title).putString(plan.appliance.id + TEXT, text).apply()
        load(context)
        return true
    }

    /** On time: an exact alarm where Android allows it (an inexact one can come an hour late and miss a cheap window). */
    private fun set(context: Context, id: String, at: Instant, title: String, text: String) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val pi = intent(context, id, title, text)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()
        if (exact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
        else alarm.setWindow(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), 5 * 60_000L, pi)
    }

    /** Alarms are gone after a restart: set the saved ones again. */
    fun restore(context: Context) {
        val p = prefs(context)
        val now = Instant.now()
        for ((id, v) in p.all) {
            val at = (v as? Long)?.let { Instant.ofEpochSecond(it) } ?: continue
            if (!at.isAfter(now)) { p.edit().remove(id).remove(id + TITLE).remove(id + TEXT).apply(); continue }
            set(context, id, at, p.getString(id + TITLE, null).orEmpty(), p.getString(id + TEXT, null).orEmpty())
        }
        load(context)
    }

    fun cancel(context: Context, id: String) {
        context.getSystemService(AlarmManager::class.java).cancel(intent(context, id, "", ""))
        prefs(context).edit().remove(id).remove(id + TITLE).remove(id + TEXT).apply()
        load(context)
    }

    private fun intent(context: Context, id: String, title: String, text: String): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction("plan-$id")
            .putExtra("id", id).putExtra("title", title).putExtra("text", text)
        return PendingIntent.getBroadcast(context, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    internal fun show(context: Context, id: String, title: String, text: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        if (canNotify(context)) NotificationManagerCompat.from(context).notify(id.hashCode(), n)
        prefs(context).edit().remove(id).remove(id + TITLE).remove(id + TEXT).apply()
        load(context)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        Reminders.show(context, id, intent.getStringExtra("title").orEmpty(), intent.getStringExtra("text").orEmpty())
    }
}

/** Sets plan reminders again after the phone restarts or the app is updated. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Reminders.restore(context)
    }
}
