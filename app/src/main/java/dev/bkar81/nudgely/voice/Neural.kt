package dev.bkar81.nudgely.voice

// Nudgely · natural voices that run on the phone (no internet once downloaded) · © BYK. All Rights Reserved.
// Engine: sherpa-onnx (Apache 2.0). Natural voices: Kokoro v1.0 (Apache 2.0). My voice: Pocket TTS by Kyutai (CC BY 4.0).
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import dev.bkar81.nudgely.App
import dev.bkar81.nudgely.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** A voice pack that is downloaded once inside the app. */
class Model(val id: String, val title: String, val file: String, val dir: String, val bytes: Long, val sha256: String, val unpackedMb: Int, val credit: String) {
    val url get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$file"
    val mb get() = Math.round(bytes / 1_000_000.0)
}

/** One natural voice in the Kokoro pack. */
data class NVoice(val sid: Int, val key: String) {
    val name get() = key.substringAfter('_').replaceFirstChar { it.uppercase() }
    val female get() = key[1] == 'f'
    val british get() = key[0] == 'b'
    val label get() = (if (british) "British" else "American") + " \u00b7 " + (if (female) "female" else "male")
    val id get() = "k:$sid"
}

object Models {
    val KOKORO = Model("kokoro", "Natural voices", "kokoro-int8-multi-lang-v1_0.tar.bz2", "kokoro-int8-multi-lang-v1_0", 132_371_493,
        "986f8279096a8feeba7debbb229c9d878cb52caed46ad53279b2a0557bf121d7", 150, "Kokoro v1.0 by hexgrad, Apache 2.0")
    val POCKET = Model("pocket", "My voice", "sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2", "sherpa-onnx-pocket-tts-int8-2026-01-26", 98_337_865,
        "f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293", 200, "Pocket TTS by Kyutai, CC BY 4.0")
    fun byId(id: String) = if (id == "pocket") POCKET else KOKORO

    /** The English voices in Kokoro v1.0, by their speaker number. */
    val VOICES: List<NVoice> = listOf("af_alloy", "af_aoede", "af_bella", "af_heart", "af_jessica", "af_kore", "af_nicole", "af_nova", "af_river", "af_sarah", "af_sky",
        "am_adam", "am_echo", "am_eric", "am_fenrir", "am_liam", "am_michael", "am_onyx", "am_puck", "am_santa",
        "bf_alice", "bf_emma", "bf_isabella", "bf_lily", "bm_daniel", "bm_fable", "bm_george", "bm_lewis").mapIndexed { i, k -> NVoice(i, k) }
    fun voice(id: String): NVoice? = id.removePrefix("k:").toIntOrNull()?.let { s -> VOICES.firstOrNull { it.sid == s } }

    fun root(ctx: Context) = File(ctx.filesDir, "models")
    fun dir(ctx: Context, m: Model) = File(root(ctx), m.dir)
    fun ready(ctx: Context, m: Model) = File(dir(ctx, m), ".ok").exists()

    // ---- download (Android's download manager keeps going when the app is closed) ----
    fun download(ctx: Context, m: Model) {
        if (ready(ctx, m) || downloading(ctx, m)) return
        val dm = ctx.getSystemService(DownloadManager::class.java)
        File(ctx.getExternalFilesDir("dl"), m.file).delete()
        val r = DownloadManager.Request(Uri.parse(m.url)).setTitle("Nudgely \u00b7 " + m.title).setDescription("Voice pack, about ${m.mb} MB")
            .setDestinationInExternalFilesDir(ctx, "dl", m.file).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedOverMetered(true).setAllowedOverRoaming(false)
        Store.putLong("dl_" + m.id, dm.enqueue(r)); Store.putStr("dlerr_" + m.id, null); Store.bump()
    }
    fun cancel(ctx: Context, m: Model) {
        val id = Store.long("dl_" + m.id); if (id > 0) runCatching { ctx.getSystemService(DownloadManager::class.java).remove(id) }
        Store.putLong("dl_" + m.id, 0); Store.bump()
    }
    fun downloading(ctx: Context, m: Model) = Store.long("dl_" + m.id) > 0 || Store.str("unpack_" + m.id) == "1"
    fun error(m: Model): String? = Store.str("dlerr_" + m.id)

    /** 0..1 while downloading, then 1 while unpacking; null when nothing is going on. */
    fun progress(ctx: Context, m: Model): Pair<Float, String>? {
        if (Store.str("unpack_" + m.id) == "1") return 1f to "Unpacking\u2026"
        val id = Store.long("dl_" + m.id); if (id <= 0) return null
        val dm = ctx.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) { Store.putLong("dl_" + m.id, 0); return null }
            val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val tot = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: m.bytes
            return when (st) {
                DownloadManager.STATUS_SUCCESSFUL -> { finished(ctx, m.id, id); 1f to "Unpacking\u2026" }
                DownloadManager.STATUS_FAILED -> { Store.putLong("dl_" + m.id, 0); Store.putStr("dlerr_" + m.id, "The download failed. Check the internet and try again."); null }
                DownloadManager.STATUS_PAUSED -> (got.toFloat() / tot) to "Waiting for internet\u2026"
                else -> (got.toFloat() / tot) to "${Math.round(got / 1_000_000.0)} of ${Math.round(tot / 1_000_000.0)} MB"
            }
        }
        return null
    }

    /** The download is complete: unpack it in the background. */
    fun finished(ctx: Context, modelId: String, dlId: Long) {
        if (Store.long("dl_$modelId") != dlId) return
        Store.putLong("dl_$modelId", 0); Store.putStr("unpack_$modelId", "1"); Store.bump()
        WorkManager.getInstance(ctx).enqueueUniqueWork("unpack_$modelId", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<UnpackWorker>().setInputData(workDataOf("m" to modelId)).build())
    }

    private val SKIP = Regex("(^|/)(test_wavs|dict|espeak-ng-data)/|lexicon-zh\\.txt$|\\.fst$|README\\.md$|generate_.*\\.py$")

    fun unpack(ctx: Context, m: Model) {
        val arc = File(ctx.getExternalFilesDir("dl"), m.file)
        try {
            if (!arc.exists()) throw Exception("The download is missing. Try again.")
            if (arc.length() != m.bytes || sha(arc) != m.sha256) throw Exception("The download was damaged. Try again.")
            val out = dir(ctx, m); val tmp = File(root(ctx), m.dir + ".tmp")
            tmp.deleteRecursively(); tmp.mkdirs()
            val base = tmp.canonicalPath + File.separator
            TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(arc), 1 shl 16))).use { tar ->
                while (true) {
                    val e = tar.nextEntry ?: break
                    val name = e.name.substringAfter('/', "")
                    if (name.isEmpty() || SKIP.containsMatchIn(name)) continue
                    val f = File(tmp, name)
                    if (!f.canonicalPath.startsWith(base)) continue
                    if (e.isDirectory) { f.mkdirs(); continue }
                    f.parentFile?.mkdirs()
                    FileOutputStream(f).use { o -> tar.copyTo(o, 1 shl 16) }
                }
            }
            Neural.release(); Lexi.reset()
            out.deleteRecursively(); if (!tmp.renameTo(out)) throw Exception("Not enough space on the phone")
            File(out, ".ok").writeText(m.id)
            Store.putStr("dlerr_" + m.id, null)
        } catch (e: Exception) {
            Store.putStr("dlerr_" + m.id, e.message ?: "Could not unpack the voice pack")
        } finally {
            arc.delete(); Store.putStr("unpack_" + m.id, null)
        }
    }

    fun remove(ctx: Context, m: Model) { Neural.release(); Lexi.reset(); dir(ctx, m).deleteRecursively(); Store.bump() }

    private fun sha(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(f).use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

class DownloadDoneReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx.applicationContext)
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
        listOf(Models.KOKORO, Models.POCKET).firstOrNull { Store.long("dl_" + it.id) == id }?.let { m ->
            val dm = ctx.getSystemService(DownloadManager::class.java)
            val ok = dm.query(DownloadManager.Query().setFilterById(id))?.use { c -> c.moveToFirst() && c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL } ?: false
            if (ok) Models.finished(ctx, m.id, id) else { Store.putLong("dl_" + m.id, 0); Store.putStr("dlerr_" + m.id, "The download failed. Check the internet and try again.") }
        }
    }
}

class UnpackWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        Store.init(applicationContext)
        val m = Models.byId(inputData.getString("m") ?: "kokoro")
        Models.unpack(applicationContext, m)
        withContext(Dispatchers.Main) {
            Store.bump()
            if (Models.ready(applicationContext, m)) { App.toast(if (m.id == "pocket") "The voice pack for my voice is ready" else "Natural voices are ready"); VoiceCache.render(applicationContext) }
            else App.toast(Models.error(m) ?: "The voice pack failed")
        }
        return Result.success()
    }
}

/** Makes speech with the downloaded voices. One engine is kept loaded at a time. */
object Neural {
    private var tts: OfflineTts? = null
    private var key = ""
    private val lock = Any()
    private var ref: Pair<FloatArray, Int>? = null
    val exec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun myVoiceFile(ctx: Context) = File(ctx.filesDir, "voice/me.wav")
    /** The whole recording, kept so the person can send it to us if their voice sounds wrong. */
    fun myRecordingFile(ctx: Context) = File(ctx.filesDir, "voice/me-full.wav")

    /** Opens the share sheet with copies of [files] (name to file), e.g. to send us a recording that sounds wrong. */
    fun share(ctx: Context, files: List<Pair<String, File>>, title: String) {
        val dir = File(ctx.cacheDir, "share"); dir.deleteRecursively(); dir.mkdirs()
        val uris = ArrayList<Uri>()
        for ((name, f) in files) if (f.exists()) {
            val c = File(dir, name); f.copyTo(c, overwrite = true)
            uris.add(androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".share", c))
        }
        if (uris.isEmpty()) { App.toast("Nothing to share yet"); return }
        val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).setType("audio/wav").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uris.size == 1) i.putExtra(Intent.EXTRA_STREAM, uris[0]) else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        ctx.startActivity(Intent.createChooser(i, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    /** My voice (a copy of the person's own voice) is left out of this version: on a phone microphone the copy didn't sound like them. */
    const val MY_VOICE_ON = false
    fun hasMyVoice(ctx: Context) = MY_VOICE_ON && myVoiceFile(ctx).exists() && Models.ready(ctx, Models.POCKET)

    /** With My voice left out, removes what an earlier test copy left behind: the voice pack, the recording and its audio. */
    fun dropMyVoice(ctx: Context) {
        if (MY_VOICE_ON) return
        if (Store.settings.voice == "me") { Store.settings.voice = "system"; Store.saveSettings() }
        runCatching {
            Models.dir(ctx, Models.POCKET).takeIf { it.exists() }?.deleteRecursively()
            File(ctx.filesDir, "voice").takeIf { it.exists() }?.deleteRecursively()
            VoiceCache.dir(ctx).listFiles()?.forEach { if (it.name.startsWith("sample_me") || it.name.startsWith("test_me")) it.delete() }
        }
    }

    /** Can this voice id speak right now? "system" always can. */
    fun usable(ctx: Context, v: String): Boolean = when {
        v == "me" -> hasMyVoice(ctx)
        v.startsWith("k:") -> Models.ready(ctx, Models.KOKORO) && Models.voice(v) != null
        else -> false
    }

    /** A friendly name for a voice id. */
    fun name(ctx: Context, v: String): String = when {
        v == "me" -> "My voice"
        v.startsWith("k:") -> Models.voice(v)?.let { it.name + " (" + it.label + ")" } ?: "Natural voice"
        else -> "Android voice"
    }

    private fun threads() = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

    private fun engine(ctx: Context, v: String): OfflineTts {
        val k = if (v == "me") "pocket" else "kokoro-" + (if (Models.voice(v)?.british == true) "gb" else "us")
        synchronized(lock) {
            tts?.let { if (key == k) return it }
            tts?.release(); tts = null; key = ""
            val cfg = if (k == "pocket") {
                val d = Models.dir(ctx, Models.POCKET).path + "/"
                OfflineTtsConfig(model = OfflineTtsModelConfig(pocket = OfflineTtsPocketModelConfig(lmFlow = d + "lm_flow.int8.onnx", lmMain = d + "lm_main.int8.onnx",
                    encoder = d + "encoder.onnx", decoder = d + "decoder.int8.onnx", textConditioner = d + "text_conditioner.onnx", vocabJson = d + "vocab.json",
                    tokenScoresJson = d + "token_scores.json"), numThreads = threads(), debug = false, provider = "cpu"))
            } else {
                val d = Models.dir(ctx, Models.KOKORO).path + "/"; val gb = k.endsWith("gb")
                OfflineTtsConfig(model = OfflineTtsModelConfig(kokoro = OfflineTtsKokoroModelConfig(model = d + "model.int8.onnx", voices = d + "voices.bin", tokens = d + "tokens.txt",
                    lexicon = Lexi.lexicons(ctx, gb), lang = if (gb) "en-gb" else "en-us"),
                    numThreads = threads(), debug = false, provider = "cpu"), maxNumSentences = 1)
            }
            val t = OfflineTts(config = cfg); tts = t; key = k
            return t
        }
    }

    fun release() { synchronized(lock) { tts?.release(); tts = null; key = "" } }

    private fun reference(ctx: Context): Pair<FloatArray, Int> {
        ref?.let { return it }
        val r = Wav.read(myVoiceFile(ctx)); ref = r; return r
    }
    fun forgetReference() { ref = null }

    /** Makes speech for [text]. [onChunk] gets audio as it is made; return false to stop. Call off the main thread. */
    fun generate(ctx: Context, v: String, text0: String, onChunk: ((FloatArray) -> Boolean)? = null, refOverride: Pair<FloatArray, Int>? = null): Pair<FloatArray, Int> = synchronized(lock) {
        // my voice: a leading pause makes the copied voice say the first word (it dropped it about 4 times in 10 without)
        val text = (if (v == "me") ", " else "") + SpeechText.prepare(text0)
        if (v != "me") {
            // words the voice doesn't know (names, plurals) get a pronunciation in the extra word list; the engine then reloads it
            val gb = Models.voice(v)?.british == true
            if (runCatching { Lexi.ensure(ctx, gb, text) }.getOrDefault(false) && key.startsWith("kokoro")) { tts?.release(); tts = null; key = "" }
        }
        val t = engine(ctx, v)
        val t0 = System.nanoTime()
        val cb: (FloatArray) -> Int = { a -> if (onChunk == null || onChunk(a)) 1 else 0 }
        val speed = Store.settings.rate.coerceIn(0.7f, 1.3f)
        val a = if (v == "me") {
            val (r, sr) = refOverride ?: reference(ctx)
            val g = GenerationConfig(speed = speed, referenceAudio = r, referenceSampleRate = sr, numSteps = 4)
            if (onChunk != null) t.generateWithConfigAndCallback(text, g, cb) else t.generateWithConfig(text, g)
        } else {
            val sid = Models.voice(v)?.sid ?: 3
            if (onChunk != null) t.generateWithCallback(text, sid, speed, cb) else t.generate(text, sid, speed)
        }
        // remember how fast this phone is (seconds of work per second of speech)
        val secs = a.samples.size / a.sampleRate.toDouble()
        if (secs > 0.5) { val rtf = (System.nanoTime() - t0) / 1e9 / secs; Store.putStr("rtf_" + (if (v == "me") "pocket" else "kokoro"), "%.2f".format(java.util.Locale.US, rtf)) }
        a.samples to a.sampleRate
    }

    fun speed(model: String): Double? = Store.str("rtf_$model")?.toDoubleOrNull()
    /** Too slow for live answers on this phone: long answers then use the Android voice (alerts still use pre-made audio). */
    fun tooSlowLive(v: String): Boolean = (speed(if (v == "me") "pocket" else "kokoro") ?: 0.0) > 2.5

    // ---- live speech in the app ----
    // Each new sound gets a number. stop() moves the number on, so an old stop can never cut off a new sound.
    private val playNo = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var track: AudioTrack? = null
    /** What the last sound did, for tests and the error message: frames sent, frames the speaker played. */
    @Volatile var lastPlay: Pair<Int, Int> = 0 to 0; private set

    /** Speaks [text] with [v]. Calls [after] when done; [failed] if the voice can't speak (the caller then uses the Android voice). */
    fun speak(ctx: Context, v: String, text: String, alarm: Boolean = false, after: (() -> Unit)?, failed: () -> Unit) {
        val no = begin()
        exec.execute {
            var ok = true
            try {
                val f = VoiceCache.cached(ctx, v, text)
                if (f != null) { val (a, sr) = Wav.read(f); playNow(a, sr, alarm, no) }
                else {
                    var tr: AudioTrack? = null; var sent = 0
                    for (s in SpeechText.sentences(text)) {
                        if (playNo.get() != no) break
                        generate(ctx, v, s, onChunk = { a ->
                            if (playNo.get() != no) false else {
                                val t = tr ?: newTrack(24_000, alarm).also { tr = it; track = it; it.play() }
                                t.write(a, 0, a.size, AudioTrack.WRITE_BLOCKING); sent += a.size; true
                            }
                        })
                    }
                    tr?.let { finish(it, sent, no) }
                }
            } catch (e: Throwable) { ok = false; lastError = e.message ?: e.javaClass.simpleName }
            finally { track = null; main.post { if (ok) after?.invoke() else failed() } }
        }
    }

    @Volatile var lastError = ""

    /** Stops what is playing now and returns the number for the next sound. */
    private fun begin(): Int { val no = playNo.incrementAndGet(); runCatching { track?.pause(); track?.flush() }; return no }

    fun stop() { playNo.incrementAndGet(); runCatching { track?.pause(); track?.flush() } }

    private fun newTrack(sr: Int, alarm: Boolean): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(if (alarm) AudioAttributes.USAGE_NOTIFICATION_EVENT else AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(sr).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT), sr * 4 / 2)).build()

    /** Waits until the speaker has played every frame that was sent (the end of a sentence was being cut), then lets go. */
    private fun finish(t: AudioTrack, sent: Int, no: Int) {
        val sr = t.sampleRate.coerceAtLeast(8000)
        val end = System.currentTimeMillis() + 3_000 + sent * 1000L / sr
        var last = -1; var still = 0
        while (playNo.get() == no && System.currentTimeMillis() < end) {
            val h = runCatching { t.playbackHeadPosition }.getOrDefault(sent)
            if (h >= sent) break
            if (h == last) { if (++still > 40) break } else { still = 0; last = h }   // 2 s with no progress: the output is stuck
            Thread.sleep(50)
        }
        lastPlay = sent to runCatching { t.playbackHeadPosition }.getOrDefault(0)
        runCatching { t.stop() }; runCatching { t.release() }
    }

    /** Plays a saved speech file and blocks until it ends (call off the main thread). */
    fun playFile(f: File, alarm: Boolean) { val (a, sr) = Wav.read(f); play(a, sr, alarm) }

    /** Plays audio and blocks until it ends (call off the main thread). Stops what was playing before. */
    fun play(a: FloatArray, sr: Int, alarm: Boolean) = playNow(a, sr, alarm, begin())

    private fun playNow(a: FloatArray, sr: Int, alarm: Boolean, no: Int) {
        val t = newTrack(sr, alarm); track = t
        try {
            t.play(); var i = 0
            while (i < a.size && playNo.get() == no) { val n = minOf(4096, a.size - i); val w = t.write(a, i, n, AudioTrack.WRITE_BLOCKING); if (w <= 0) break; i += w }
            finish(t, i, no)
        } finally { if (track === t) track = null }
    }
}

/** Small WAV reader/writer (mono, 16-bit). */
object Wav {
    fun write(f: File, a: FloatArray, sr: Int) {
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".part")
        DataOutputStream(java.io.BufferedOutputStream(FileOutputStream(tmp))).use { o ->
            val data = a.size * 2
            fun le32(v: Int) = o.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
            fun le16(v: Int) = o.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array())
            o.writeBytes("RIFF"); le32(36 + data); o.writeBytes("WAVEfmt "); le32(16); le16(1); le16(1); le32(sr); le32(sr * 2); le16(2); le16(16)
            o.writeBytes("data"); le32(data)
            val bb = ByteBuffer.allocate(a.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            a.forEach { bb.putShort((it.coerceIn(-1f, 1f) * 32767f).toInt().toShort()) }
            o.write(bb.array())
        }
        tmp.renameTo(f)
    }

    fun read(f: File): Pair<FloatArray, Int> {
        RandomAccessFile(f, "r").use { r ->
            val b = ByteArray(r.length().toInt()); r.readFully(b)
            val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            var p = 12; var sr = 24_000; var ch = 1; var bits = 16
            while (p + 8 <= b.size) {
                val id = String(b, p, 4); val len = bb.getInt(p + 4)
                if (id == "fmt ") { ch = bb.getShort(p + 10).toInt(); sr = bb.getInt(p + 12); bits = bb.getShort(p + 22).toInt() }
                if (id == "data") {
                    val n = minOf(len, b.size - p - 8) / (bits / 8) / ch
                    val out = FloatArray(n)
                    for (i in 0 until n) out[i] = if (bits == 16) bb.getShort(p + 8 + i * 2 * ch) / 32768f else bb.getFloat(p + 8 + i * 4 * ch)
                    return out to sr
                }
                p += 8 + len + (len and 1)
            }
        }
        return FloatArray(0) to 24_000
    }
}


/** The natural voice's word lists: the main one plus an extra one Nudgely writes for words the main one lacks. */
object Lexi {
    private var lang = ""
    private val good = HashSet<String>()          // words already checked (known, or nothing to add)
    private var extra = LinkedHashMap<String, String>()
    private var tokens: Set<String>? = null

    private fun base(ctx: Context, gb: Boolean) = File(Models.dir(ctx, Models.KOKORO), if (gb) "lexicon-gb-en.txt" else "lexicon-us-en.txt")
    private fun extraFile(ctx: Context, gb: Boolean) = File(Models.dir(ctx, Models.KOKORO), if (gb) "lexicon-extra-gb.txt" else "lexicon-extra-us.txt")

    /** The lexicon setting for the engine: the main list, plus the extra list when it has words. */
    fun lexicons(ctx: Context, gb: Boolean): String {
        val x = extraFile(ctx, gb)
        return base(ctx, gb).path + if (x.length() > 0) "," + x.path else ""
    }

    private fun load(ctx: Context, gb: Boolean) {
        val l = if (gb) "gb" else "us"
        if (lang == l) return
        lang = l; good.clear(); extra = LinkedHashMap()
        val x = extraFile(ctx, gb)
        if (x.exists()) x.forEachLine { line -> val k = line.substringBefore(' '); if (k.isNotEmpty() && ' ' in line) extra[k] = line.substringAfter(' ') }
        if (tokens == null) tokens = File(Models.dir(ctx, Models.KOKORO), "tokens.txt").readLines().map { it.substringBeforeLast(' ') }.filter { it.isNotEmpty() }.toSet()
    }

    /** Adds words in [text] that the voice doesn't know to the extra list. True when the list changed. */
    @Synchronized fun ensure(ctx: Context, gb: Boolean, text: String): Boolean {
        load(ctx, gb)
        val todo = Oov.words(text).filterKeys { it !in good && it !in extra }
        if (todo.isEmpty()) return false
        val need = todo.keys.flatMap { Oov.candidates(it) }.toHashSet()
        val known = HashMap<String, String>()
        base(ctx, gb).bufferedReader().useLines { lines -> lines.forEach { line ->
            val sp = line.indexOf(' ')
            if (sp > 0) { val k = line.substring(0, sp); if (k in need && k !in known) known[k] = line.substring(sp + 1) }
        } }
        var changed = false
        for ((w, caps) in todo) {
            val p = Oov.build(w, caps, known, tokens ?: emptySet())
            if (p == null) good.add(w) else { extra[w] = p; changed = true }
        }
        if (good.size > 20_000) good.clear()
        if (changed) {
            val f = extraFile(ctx, gb); val tmp = File(f.path + ".tmp")
            tmp.writeText(extra.entries.joinToString("") { it.key + " " + it.value + "\n" })
            tmp.renameTo(f)
        }
        return changed
    }

    /** Forget the extra lists (the voice pack was removed). */
    @Synchronized fun reset() { lang = ""; good.clear(); extra = LinkedHashMap(); tokens = null }
}
