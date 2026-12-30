package dev.bkar81.nudgely.brief

// Nudgely · morning briefing and evening wrap-up · © BYK. All Rights Reserved.
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.MainActivity
import dev.bkar81.nudgely.R
import dev.bkar81.nudgely.alerts.ActionReceiver
import dev.bkar81.nudgely.alerts.Alarms
import dev.bkar81.nudgely.alerts.Alerts
import dev.bkar81.nudgely.data.DayEvent
import dev.bkar81.nudgely.data.Extras
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.google.Google
import dev.bkar81.nudgely.logic.Answer
import dev.bkar81.nudgely.logic.Assistant
import dev.bkar81.nudgely.logic.DAYMS
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.Parser
import dev.bkar81.nudgely.voice.Voice
import dev.bkar81.nudgely.voice.VoiceCache
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

object Briefing {
    const val CH = "briefings"
    const val BRIEF_ID = 7101
    const val WRAP_ID = 7102

    private fun today() = java.time.LocalDate.now().toString()
    fun briefedToday() = Store.str("briefDay") == today()
    fun markBriefed() = Store.putStr("briefDay", today())
    fun wrappedToday() = Store.str("wrapDay") == today()
    fun markWrapped() = Store.putStr("wrapDay", today())

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(NotificationChannel(CH, "Briefings", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Your morning briefing and evening wrap-up"
        })
    }

    private fun s(n: Int) = if (n == 1) "" else "s"
    private fun list(items: List<String>) = when (items.size) { 0 -> ""; 1 -> items[0]; 2 -> items[0] + " and " + items[1]; else -> items.dropLast(1).joinToString(", ") + ", and " + items.last() }

    /** "Good morning, Karthik. Today you have 3 reminders…" */
    fun morning(evs: List<DayEvent>?): Answer {
        val now = System.currentTimeMillis(); val sod = Parser.sod(now); val end = sod + DAYMS
        val name = Store.myName().substringBefore(' ')
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val hello = (if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else "Good evening") + (if (name.isNotEmpty()) ", $name" else "") + "."
        val today = Store.notes.filter { !it.done && it.due != null && it.due!! in sod until end }.sortedBy { it.due }
        val late = Store.notes.filter { !it.done && it.due != null && it.due!! < sod }.sortedBy { it.due }
        val urgent = Store.notes.filter { !it.done && it.due == null && it.prio == 3 }
        val places = Extras.activeLinks().mapNotNull { k -> Store.byId(k.note)?.let { n -> n to (Extras.placeById(k.place)?.name ?: "") } }
        val ev = evs.orEmpty()
        val parts = mutableListOf(hello); val lines = mutableListOf<String>()
        if (ev.isNotEmpty()) {
            parts.add("Your calendar has ${ev.size} event${s(ev.size)}: " + list(ev.take(5).map { it.title + if (it.allDay) ", all day" else " at " + Logic.fmtTime(it.start) }) + ".")
            ev.forEach { lines.add((if (it.allDay) "All day" else Logic.fmtTime(it.start)) + " \u00b7 " + it.title + " (calendar)") }
        }
        if (today.isNotEmpty()) {
            parts.add((if (ev.isNotEmpty()) "And you have " else "Today you have ") + "${today.size} reminder${s(today.size)}: " + list(today.take(6).map { it.title + " at " + Logic.fmtTime(it.due!!) }) + ".")
            today.forEach { lines.add(Logic.fmtTime(it.due!!) + " \u00b7 " + it.title) }
        }
        if (late.isNotEmpty()) { parts.add("From before, ${late.size} still open: " + list(late.take(4).map { it.title }) + "."); late.forEach { lines.add("Overdue \u00b7 " + it.title) } }
        if (urgent.isNotEmpty()) { parts.add("High priority: " + list(urgent.take(3).map { it.title }) + "."); urgent.forEach { lines.add("High priority \u00b7 " + it.title) } }
        if (places.isNotEmpty()) { parts.add("And I\u2019ll remind you at a place: " + list(places.take(3).map { it.first.title + " at the " + it.second }) + "."); places.forEach { lines.add("At the ${it.second} \u00b7 ${it.first.title}") } }
        if (parts.size == 1) parts.add("Nothing is planned today. Tell me if you want to add something.")
        else parts.add("Have a good day!")
        return Answer("Morning briefing", if (lines.isEmpty()) "Nothing planned today." else "${lines.size} thing${s(lines.size)} for today", lines, parts.joinToString(" "), icon = "sun")
    }

    /** "Here's your wrap-up. You finished… Shall I move them to tomorrow?" */
    fun evening(): Answer {
        val done = Assistant.doneTodayList(); val left = Assistant.leftovers()
        val lines = done.map { "\u2713 " + it.title } + left.map { "Left \u00b7 " + it.title + " \u00b7 " + Logic.fmtTime(it.due!!) }
        val p = mutableListOf("Here\u2019s your wrap-up.")
        p.add(if (done.isEmpty()) "Nothing was ticked off today." else "You finished ${done.size} thing${s(done.size)}: " + list(done.take(5).map { it.title }) + ".")
        if (left.isEmpty()) { p.add("Nothing is left for today. Well done!"); return Answer("Evening wrap-up", "${done.size} done, nothing left", lines, p.joinToString(" "), icon = "checkc") }
        p.add("${left.size} ${if (left.size == 1) "is" else "are"} left: " + list(left.take(5).map { it.title }) + ". Shall I move ${if (left.size == 1) "it" else "them"} to tomorrow?")
        return Answer("Evening wrap-up", "${done.size} done, ${left.size} left", lines, p.joinToString(" "), yes = "Move to tomorrow", no = "Leave them",
            onYes = { val k = Assistant.moveLeftovers(); "Moved $k to tomorrow" }, icon = "calm")
    }

    // ---------- alarms ----------
    private fun pi(ctx: Context, what: String, flags: Int): PendingIntent? = PendingIntent.getBroadcast(ctx, what.hashCode(),
        Intent(ctx, BriefReceiver::class.java).setAction("dev.bkar81.nudgely.$what").setData(Uri.parse("nudgely://brief/$what")), flags or PendingIntent.FLAG_IMMUTABLE)

    private fun nextAt(h: Int, m: Int): Long {
        val now = System.currentTimeMillis(); var t = Parser.setHM(Parser.sod(now), h, m)
        if (t <= now + 30_000) t = Parser.setHM(Parser.addDays(Parser.sod(now), 1), h, m)
        return t
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java); val s = Store.settings
        fun set(what: String, on: Boolean, h: Int, m: Int) {
            val p = pi(ctx, what, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
            if (!on) { am.cancel(p); return }
            val at = nextAt(h, m)
            try { if (Alarms.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
            catch (_: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
        }
        set("BRIEF", s.briefMode == "time", s.briefHour, s.briefMin)
        set("WRAP", s.wrapOn, s.wrapHour, s.wrapMin)
    }

    fun notifyAnswer(ctx: Context, a: Answer, id: Int, extra: String) {
        if (!Alerts.canNotify(ctx)) return
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra(extra, true).setData(Uri.parse("nudgely://open/$extra"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat_bell).setColor(0xFFF26B2B.toInt())
            .setContentTitle(a.title).setContentText(a.text).setStyle(NotificationCompat.BigTextStyle().bigText(a.say))
            .setContentIntent(open).setAutoCancel(true)
        if (a.onYes != null && id == WRAP_ID) b.addAction(0, "Move to tomorrow", PendingIntent.getBroadcast(ctx, 7199,
            Intent(ctx, ActionReceiver::class.java).setAction("dev.bkar81.nudgely.moveleft").setData(Uri.parse("nudgely://moveleft")), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        try { NotificationManagerCompat.from(ctx).notify(id, b.build()) } catch (_: SecurityException) {}
    }
}

class BriefReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext); Briefing.channel(ctx)
        val what = intent.action?.substringAfterLast('.') ?: return
        val pending = goAsync()
        MainScope().launch {
            var say: String? = null
            try {
                if (what == "BRIEF") {
                    Briefing.markBriefed()
                    val evs = if (Google.wasConnected() && Store.settings.showEvents) withTimeoutOrNull(6_000) { runCatching { Google.readDay(ctx, Parser.sod(System.currentTimeMillis())) }.getOrNull() } else null
                    val a = Briefing.morning(evs)
                    if (App.visible > 0) App.briefs.tryEmit("brief") else { Briefing.notifyAnswer(ctx, a, Briefing.BRIEF_ID, "brief"); say = a.say }
                } else if (what == "WRAP") {
                    Briefing.markWrapped()
                    val a = Briefing.evening()
                    if (App.visible > 0) App.briefs.tryEmit("wrap") else { Briefing.notifyAnswer(ctx, a, Briefing.WRAP_ID, "wrap"); say = a.say }
                }
            } finally {
                Briefing.schedule(ctx)
                val t = say
                val s = Store.settings
                val am = ctx.getSystemService(android.media.AudioManager::class.java)
                if (t != null && s.readAloud && s.speakClosed && am.ringerMode == android.media.AudioManager.RINGER_MODE_NORMAL)
                    Voice.speakOnce(ctx.applicationContext, t, maxMs = 45_000) { runCatching { pending.finish() } }
                else runCatching { pending.finish() }
            }
        }
    }
}
