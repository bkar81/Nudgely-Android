package dev.bkar81.nudgely.alerts

// Nudgely · alarms that ring and nag when the app is closed · © BYK. All Rights Reserved.
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.bkar81.nudgely.AlertActivity
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.R
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.MIN
import dev.bkar81.nudgely.voice.Voice

object Alerts {
    const val CH = "reminders"
    /** Notes whose alert is waiting to be shown in the app. */
    val queue = ArrayDeque<String>()

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(
            NotificationChannel(CH, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Your Nudgely reminders, and the nudges until you tick them off"; enableVibration(true)
            })
    }

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Shows every note that is due now (same rules as the web app). Returns the notes that alerted. */
    fun fireDue(ctx: Context): List<Note> {
        val now = System.currentTimeMillis(); val out = mutableListOf<Note>()
        val gap = Store.settings.nagMinutes.coerceAtLeast(1) * MIN
        for (n in Store.notes.toList()) {
            val due = n.due ?: continue
            if (n.done || due > now) continue
            val l = Store.listOf(n); if (!l.alerts) continue
            val la = n.lastAlert
            if (la != null && (!n.nag || !Store.writable(l) || now - la < gap - 5_000)) continue
            n.lastAlert = now; out.add(n)
        }
        if (out.isEmpty()) return out
        Store.save()
        out.forEach { notify(ctx, it); if (it.id !in queue) queue.addLast(it.id) }
        if (App.visible > 0) {
            ctx.startActivity(Intent(ctx, AlertActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("id", out.first().id))
        }
        return out
    }

    fun notify(ctx: Context, n: Note) {
        if (!canNotify(ctx)) return
        val rid = n.id.hashCode()
        val open = PendingIntent.getActivity(ctx, rid, Intent(ctx, AlertActivity::class.java).putExtra("id", n.id).setData(Uri.parse("nudgely://alert/" + n.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val l = Store.listOf(n); val due = n.due ?: System.currentTimeMillis()
        val b = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat_bell)
            .setColor(0xFFF26B2B.toInt())
            .setContentTitle("\u23f0 " + n.title)
            .setContentText(n.notes.ifEmpty { (if (due < System.currentTimeMillis() - MIN) "Due " + Logic.relTxt(due) + " · " else "Due ") + Logic.fmtTime(due) + if (l.def) "" else " · " + l.name })
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(false)
        if (Store.canEdit(n)) {
            b.addAction(0, "\u2713 Done", act(ctx, "done", n.id))
            b.addAction(0, "Snooze ${Store.settings.nagMinutes} min", act(ctx, "snooze", n.id))
            b.addAction(0, "Tomorrow", act(ctx, "tomorrow", n.id))
        }
        try { NotificationManagerCompat.from(ctx).notify(rid, b.build()) } catch (_: SecurityException) {}
    }

    private fun act(ctx: Context, a: String, id: String) = PendingIntent.getBroadcast(ctx, (a + id).hashCode(),
        Intent(ctx, ActionReceiver::class.java).setAction("dev.bkar81.nudgely.$a").putExtra("id", id).setData(Uri.parse("nudgely://$a/$id")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun cancel(ctx: Context, id: String) { NotificationManagerCompat.from(ctx).cancel(id.hashCode()); queue.remove(id) }

    /** Done / snooze / tomorrow from a notification or the alert screen. */
    fun apply(ctx: Context, action: String, id: String, minutes: Int? = null): String? {
        val n = Store.byId(id) ?: return null
        cancel(ctx, id)
        return when (action) {
            "done" -> Logic.markDone(n)?.first
            "snooze" -> Logic.snooze(n, minutes ?: Store.settings.nagMinutes)
            "tomorrow" -> Logic.snooze(n, 0, Logic.tomorrowMorning())
            "delete" -> { Logic.remove(n); "Deleted" }
            else -> null
        }
    }
}

object Alarms {
    private const val KEY = "alarmIds"

    fun canExact(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pi(ctx: Context, id: String, flags: Int): PendingIntent? = PendingIntent.getBroadcast(ctx, id.hashCode(),
        Intent(ctx, AlarmReceiver::class.java).setAction("dev.bkar81.nudgely.FIRE").setData(Uri.parse("nudgely://n/$id")), flags or PendingIntent.FLAG_IMMUTABLE)

    /** When this note should ring next, or null. */
    fun nextAt(n: Note, now: Long = System.currentTimeMillis()): Long? {
        val due = n.due ?: return null
        if (n.done) return null
        val l = Store.listOf(n); if (!l.alerts) return null
        val la = n.lastAlert
        return when {
            la == null -> maxOf(due, now + 1_000)
            n.nag && Store.writable(l) -> maxOf(la + Store.settings.nagMinutes.coerceAtLeast(1) * MIN, now + 1_000)
            else -> null
        }
    }

    fun rescheduleAll(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val old = (Store.str(KEY) ?: "").split(",").filter { it.isNotEmpty() }.toSet()
        val now = System.currentTimeMillis(); val set = mutableSetOf<String>()
        val exact = canExact(ctx)
        for (n in Store.notes) {
            val at = nextAt(n, now) ?: continue
            val p = pi(ctx, n.id, PendingIntent.FLAG_UPDATE_CURRENT) ?: continue
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            } catch (_: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
            set.add(n.id)
        }
        (old - set).forEach { id -> pi(ctx, id, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() } }
        Store.putStr(KEY, set.joinToString(","))
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext)
        val fired = Alerts.fireDue(ctx)
        Alarms.rescheduleAll(ctx)
        val s = Store.settings
        if (fired.isEmpty() || App.visible > 0 || !s.readAloud || !s.speakClosed) return
        val am = ctx.getSystemService(AudioManager::class.java)
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        // read it out loud: "Reminder. Buy a milk packet."
        val pending = goAsync()
        val text = if (fired.size == 1) "Reminder. " + fired[0].title else "You have ${fired.size} reminders. " + fired.take(3).joinToString(". ") { it.title }
        Voice.speakOnce(ctx.applicationContext, text) { runCatching { pending.finish() } }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext)
        val id = intent.getStringExtra("id") ?: return
        val a = intent.action?.substringAfterLast('.') ?: return
        Alerts.apply(ctx, a, id)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext)
        Alarms.rescheduleAll(ctx)
        Alerts.fireDue(ctx)
    }
}
