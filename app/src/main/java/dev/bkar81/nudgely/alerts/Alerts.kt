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
import dev.bkar81.nudgely.data.Extras
import dev.bkar81.nudgely.logic.Commands
import dev.bkar81.nudgely.voice.Voice
import dev.bkar81.nudgely.voice.VoiceCache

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

    /** How long to wait before asking again, or null when it rings only once. Nagging notes ask often; others follow up gently. */
    fun repeatGap(n: Note): Long? {
        if (!Store.writable(Store.listOf(n)) || Extras.noFollow(n.id)) return null
        if (n.nag) return Store.settings.nagMinutes.coerceAtLeast(1) * MIN
        if (Store.settings.followUps) return Store.settings.followMinutes.coerceAtLeast(5) * MIN
        return null
    }

    /** Notes asked about again (follow-ups), so the alert asks "Did you…?" */
    val follow = mutableSetOf<String>()

    /** Shows every note that is due now (same rules as the web app). Returns the notes that alerted. */
    fun fireDue(ctx: Context): List<Note> {
        val now = System.currentTimeMillis(); val out = mutableListOf<Note>()
        for (n in Store.notes.toList()) {
            val due = n.due ?: continue
            if (n.done || due > now) continue
            val l = Store.listOf(n); if (!l.alerts) continue
            val la = n.lastAlert
            if (la != null) { val gap = repeatGap(n) ?: continue; if (now - la < gap - 5_000) continue; follow.add(n.id) } else follow.remove(n.id)
            n.lastAlert = now; out.add(n)
        }
        if (out.isEmpty()) return out
        Store.save()
        out.forEach { notify(ctx, it); if (it.id !in queue) queue.addLast(it.id) }
        if (App.visible > 0) {
            ctx.startActivity(Intent(ctx, AlertActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("id", out.first().id))
        }
        dev.bkar81.nudgely.widget.NudgelyWidget.update(ctx)
        return out
    }

    /** Reads fired reminders aloud when the app is closed (in the note's own voice when its speech is ready). */
    fun speakFired(ctx: Context, fired: List<Note>, prefix: String = "", pending: android.content.BroadcastReceiver.PendingResult? = null) {
        val s = Store.settings
        val am = ctx.getSystemService(AudioManager::class.java)
        if (fired.isEmpty() || App.visible > 0 || !s.readAloud || !s.speakClosed || am.ringerMode != AudioManager.RINGER_MODE_NORMAL) { pending?.finish(); return }
        val one = fired.size == 1
        val n0 = fired[0]
        val text = if (one) (if (n0.id in follow) VoiceCache.followText(n0) else VoiceCache.ringText(n0)) else "You have ${fired.size} reminders. " + fired.take(3).joinToString(". ") { it.title }
        val voice = if (one) VoiceCache.voiceFor(ctx, n0) else VoiceCache.voiceFor(ctx, null)
        val full = prefix + text
        // pre-made speech can only be used when nothing is added in front of it
        Voice.speakAlarm(ctx.applicationContext, if (prefix.isEmpty()) full else full, if (prefix.isEmpty()) voice else "system") { runCatching { pending?.finish() } }
    }

    fun notify(ctx: Context, n: Note) {
        if (!canNotify(ctx)) return
        val rid = n.id.hashCode()
        val open = PendingIntent.getActivity(ctx, rid, Intent(ctx, AlertActivity::class.java).putExtra("id", n.id).setData(Uri.parse("nudgely://alert/" + n.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val l = Store.listOf(n); val due = n.due ?: System.currentTimeMillis()
        val isFollow = n.id in follow
        val b = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat_bell)
            .setColor(0xFFF26B2B.toInt())
            .setContentTitle(if (isFollow) "\ud83d\udd14 " + Commands.followUp(n.title) else "\u23f0 " + n.title)
            .setContentText(n.notes.ifEmpty { (if (due < System.currentTimeMillis() - MIN) "Due " + Logic.relTxt(due) + " · " else "Due ") + Logic.fmtTime(due) + if (l.def) "" else " · " + l.name })
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(false)
        if (Store.canEdit(n) && isFollow) {
            b.addAction(0, "\u2713 Yes, done", act(ctx, "done", n.id))
            b.addAction(0, "Not yet", act(ctx, "notyet", n.id))
            b.addAction(0, "Stop asking", act(ctx, "stop", n.id))
        } else if (Store.canEdit(n)) {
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
            // a follow-up answered "not yet": ask again after the usual gap
            "notyet" -> { n.lastAlert = System.currentTimeMillis(); Store.save(); Alarms.rescheduleAll(ctx); "Okay, I\u2019ll ask again later" }
            "stop" -> { Extras.setNoFollow(n.id, true); n.nag = false; Logic.touch(n); "I won\u2019t ask about it again" }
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
        val la = n.lastAlert ?: return maxOf(due, now + 1_000)
        val gap = Alerts.repeatGap(n) ?: return null
        return maxOf(la + gap, now + 1_000)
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
        if (fired.isEmpty()) return
        // read it out loud: "Reminder. Buy a milk packet." or "Did you buy the milk packet?"
        Alerts.speakFired(ctx, fired, pending = goAsync())
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext)
        val a = intent.action?.substringAfterLast('.') ?: return
        if (a == "moveleft") {
            NotificationManagerCompat.from(ctx).cancel(dev.bkar81.nudgely.brief.Briefing.WRAP_ID)
            val k = dev.bkar81.nudgely.logic.Assistant.moveLeftovers(); App.toast("Moved $k to tomorrow"); return
        }
        val id = intent.getStringExtra("id") ?: return
        Alerts.apply(ctx, a, id)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext)
        Alarms.rescheduleAll(ctx)
        Alerts.fireDue(ctx)
        dev.bkar81.nudgely.brief.Briefing.schedule(ctx)
        dev.bkar81.nudgely.places.Places.register(ctx, force = true)
        dev.bkar81.nudgely.widget.NudgelyWidget.update(ctx)
    }
}
