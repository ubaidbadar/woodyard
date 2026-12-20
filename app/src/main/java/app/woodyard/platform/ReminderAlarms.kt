package app.woodyard.platform

import androidx.core.content.edit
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.woodyard.MainActivity
import app.woodyard.R
import app.woodyard.data.model.Reminder
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Keeps a phone alarm at 9 AM for every reminder that is not done yet. Alarms are set on the
 * phone, so the notification comes without internet. Asks for notification permission once
 * (Android 13+) when there is something to remind.
 */
@Suppress("ComposableNaming") // a "use" hook, like the others
@Composable
fun useReminderAlarms(reminders: List<Reminder>?) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(reminders) {
        val list = reminders ?: return@LaunchedEffect
        val upcoming = ReminderAlarms.schedule(context, list)
        if (upcoming > 0 && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

internal object ReminderAlarms {
    private const val PREFS = "woodyard-alarms"
    private const val KEY = "alarms"
    const val ACTION = "app.woodyard.REMINDER"
    private const val CHANNEL = "reminders"
    private val nineAm = LocalTime.of(9, 0)

    /** One saved alarm: what the receiver needs to show it, also after the phone restarts. */
    private data class Alarm(val id: String, val at: Long, val title: String, val text: String) {
        fun line() = listOf(id, at.toString(), title, text).joinToString("\t") { it.replace("\t", " ").replace("\n", " ") }
        companion object {
            fun parse(line: String) = line.split("\t").takeIf { it.size == 4 }?.let { Alarm(it[0], it[1].toLong(), it[2], it[3]) }
        }
    }

    /** Replaces all alarms with the given reminders. Returns how many are set. */
    fun schedule(context: Context, reminders: List<Reminder>): Int {
        val now = System.currentTimeMillis()
        val alarms = reminders.filter { !it.done && !it.date.isBefore(LocalDate.now()) }.map {
            val at = it.date.atTime(nineAm).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            Alarm(it.id, at, it.title, "${Fmt.rs(it.amount)} · ${it.detail}".trimEnd(' ', '·'))
        }.filter { it.at > now }
        saved(context).forEach { cancel(context, it.id) }
        alarms.forEach { set(context, it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, alarms.joinToString("\n") { it.line() }) }
        return alarms.size
    }

    /** After the phone restarts, alarms are gone; set them again from what was saved. */
    fun restore(context: Context) {
        val now = System.currentTimeMillis()
        saved(context).filter { it.at > now }.forEach { set(context, it) }
    }

    private fun saved(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY, null).orEmpty().lines().mapNotNull(Alarm::parse)

    private fun intent(context: Context, a: Alarm?, id: String) = PendingIntent.getBroadcast(
        context, id.hashCode(),
        Intent(context, ReminderReceiver::class.java).setAction(ACTION).putExtra("id", id)
            .putExtra("title", a?.title).putExtra("text", a?.text),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Inexact alarm (no special permission); Android may deliver it a few minutes late. */
    private fun set(context: Context, a: Alarm) {
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at, intent(context, a, a.id))
    }

    private fun cancel(context: Context, id: String) {
        context.getSystemService(AlarmManager::class.java)?.cancel(intent(context, null, id))
    }

    fun show(context: Context, id: String, title: String, text: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) manager.notify(id.hashCode(), n)
    }
}

/** Shows a reminder at its time, and sets the alarms again after the phone restarts. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ReminderAlarms.ACTION -> ReminderAlarms.show(
                context, intent.getStringExtra("id").orEmpty(),
                intent.getStringExtra("title") ?: "Reminder", intent.getStringExtra("text").orEmpty(),
            )
            Intent.ACTION_BOOT_COMPLETED -> ReminderAlarms.restore(context)
        }
    }
}
