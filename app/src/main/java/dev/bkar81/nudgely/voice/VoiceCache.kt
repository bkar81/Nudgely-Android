package dev.bkar81.nudgely.voice

// Nudgely · speech made ahead of time, so a reminder speaks at once when it rings · © BYK. All Rights Reserved.
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.bkar81.nudgely.data.Extras
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.Commands
import dev.bkar81.nudgely.logic.DAYMS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

object VoiceCache {
    fun dir(ctx: Context) = File(ctx.filesDir, "voicecache")
    private fun key(v: String, text: String): String {
        val md = MessageDigest.getInstance("SHA-1").digest("$v|${Store.settings.rate}|${SpeechText.prepare(text)}".toByteArray())
        return md.joinToString("") { "%02x".format(it) }
    }
    fun file(ctx: Context, v: String, text: String) = File(dir(ctx), key(v, text) + ".wav")
    fun cached(ctx: Context, v: String, text: String): File? = file(ctx, v, text).takeIf { it.exists() && it.length() > 100 }

    /** The voice a note speaks with: its own choice, or the Settings voice. Falls back to the Android voice. */
    fun voiceFor(ctx: Context, n: Note?): String {
        // the reminder's own voice, else the Settings voice, else the Android voice
        val own = n?.let { Extras.voiceOf(it.id) }?.ifEmpty { null }
        return listOfNotNull(own, Store.settings.voice).firstOrNull { it == "system" || Neural.usable(ctx, it) } ?: "system"
    }

    /** What a note says when it rings, and when Nudgely follows up. */
    fun ringText(n: Note): String {
        val l = Store.listOf(n)
        return if (Store.canEdit(n)) "Reminder. " + n.title else "Reminder from ${l.name}. " + n.title
    }
    fun followText(n: Note) = Commands.followUp(n.title)

    /** Makes the speech for coming reminders in the background. */
    fun render(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork("render", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<RenderWorker>().build())
    }

    /** The speech that should exist now: notes due in the next 3 days, place reminders and the first 60 by time. */
    fun wanted(ctx: Context): List<Triple<String, String, File>> {
        val now = System.currentTimeMillis(); val out = mutableListOf<Triple<String, String, File>>()
        val links = Extras.activeLinks().map { it.note }.toSet()
        Store.notes.filter { !it.done && ((it.due != null && it.due!! < now + 3 * DAYMS) || it.id in links) }.sortedBy { it.due ?: now }.take(60).forEach { n ->
            val v = voiceFor(ctx, n); if (v == "system") return@forEach
            val early = if (n.due != null) Extras.alertsOf(n).map { dev.bkar81.nudgely.alerts.Alerts.earlyText(n, it) } else emptyList()
            (listOf(ringText(n), followText(n)) + early).forEach { t -> out.add(Triple(v, t, file(ctx, v, t))) }
        }
        return out
    }
}

class RenderWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        Store.init(ctx)
        repeat(3) {
            val want = withContext(Dispatchers.Main) { VoiceCache.wanted(ctx) }
            val todo = want.filter { !it.third.exists() }
            // tidy old files
            val keep = want.map { it.third.name }.toSet()
            VoiceCache.dir(ctx).listFiles()?.forEach { f -> if (f.name !in keep && !f.name.startsWith("sample_") && System.currentTimeMillis() - f.lastModified() > 3_600_000) f.delete() }
            if (todo.isEmpty()) return Result.success()
            for ((v, t, f) in todo) {
                if (isStopped) return Result.success()
                runCatching { val (a, sr) = Neural.generate(ctx, v, t); if (a.isNotEmpty()) Wav.write(f, a, sr) }
            }
        }
        return Result.success()
    }
}
