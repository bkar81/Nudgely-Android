package dev.bkar81.nudgely.voice

// Nudgely · voice in and out, using only the phone's own engines · © BYK. All Rights Reserved.
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dev.bkar81.nudgely.data.Store
import java.util.Locale

object Voice {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val main = Handler(Looper.getMainLooper())
    private var pending: Pair<String, (() -> Unit)?>? = null
    private val done = HashMap<String, () -> Unit>()
    private var app: Context? = null

    private fun locale(): Locale = Locale.forLanguageTag(Store.settings.lang)

    fun init(ctx: Context) {
        app = ctx.applicationContext
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { st ->
            ready = st == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { id?.let { k -> done.remove(k)?.let { main.post(it) } } }
                    @Deprecated("old") override fun onError(id: String?) { id?.let { k -> done.remove(k)?.let { main.post(it) } } }
                })
                pending?.let { (t, cb) -> pending = null; speak(t, cb) }
            } else pending?.second?.let { main.post(it) }
        }
    }

    /** Speaks in the app with [voice] (or the Settings voice). [after] runs when it has finished (or failed). */
    fun speak(text: String, after: (() -> Unit)? = null, force: Boolean = false, voice: String? = null) {
        if (!Store.settings.readAloud && !force) { after?.let { main.post(it) }; return }
        val ctx = app
        val v = voice ?: Store.settings.voice
        if (ctx != null && v != "system" && Neural.usable(ctx, v) &&
            !(Neural.tooSlowLive(v) && text.length > 160 && VoiceCache.cached(ctx, v, text) == null)) {
            tts?.stop()
            Neural.speak(ctx, v, text, after = after, failed = { systemSpeak(text, after) })
            return
        }
        systemSpeak(text, after)
    }

    private fun systemSpeak(text: String, after: (() -> Unit)?) {
        val t = tts
        if (t == null || !ready) { pending = text to after; return }
        t.language = locale(); t.setSpeechRate(Store.settings.rate)
        val id = "u" + System.nanoTime()
        after?.let { done[id] = it; main.postDelayed({ done.remove(id)?.invoke() }, 15_000) }
        t.speak(SpeechText.sayAs(text), TextToSpeech.QUEUE_FLUSH, null, id)
    }
    fun stop() { tts?.stop(); Neural.stop() }

    /** Speaks from the background (alarm): pre-made speech in the note's voice when there is some, else the Android voice. */
    fun speakAlarm(ctx: Context, text: String, voice: String, finished: () -> Unit) {
        val f = if (voice != "system") VoiceCache.cached(ctx, voice, text) else null
        if (f == null) { speakOnce(ctx, text, finished = finished); return }
        var over = false
        val end = { if (!over) { over = true; finished() } }
        // wait for the whole recording (a fixed 9.5 s cap cut longer reminders short)
        val secs = ((f.length() - 44).coerceAtLeast(0) / 2.0 / 24_000).coerceAtMost(60.0)
        main.postDelayed({ end() }, 4_000L + (secs * 1000).toLong())
        Neural.exec.execute {
            runCatching { Thread.sleep(900); Neural.playFile(f, alarm = true) }.onFailure { main.post { speakOnce(ctx, text) { end() } }; return@execute }
            main.post { end() }
        }
    }

    /** Speaks once from the background (alarm), then lets go of the engine. */
    fun speakOnce(ctx: Context, text: String, maxMs: Long = 9_000, finished: () -> Unit) {
        var e: TextToSpeech? = null; var over = false
        val end = { if (!over) { over = true; runCatching { e?.shutdown() }; finished() } }
        main.postDelayed({ end() }, maxMs)
        e = TextToSpeech(ctx) { st ->
            val x = e
            if (st != TextToSpeech.SUCCESS || x == null) { main.post { end() }; return@TextToSpeech }
            x.language = locale(); x.setSpeechRate(Store.settings.rate)
            x.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            x.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { main.post { end() } }
                @Deprecated("old") override fun onError(id: String?) { main.post { end() } }
            })
            main.postDelayed({ x.speak(SpeechText.sayAs(text), TextToSpeech.QUEUE_FLUSH, null, "bg") }, 900) // let the notification sound play first
        }
    }

    fun available(ctx: Context) = SpeechRecognizer.isRecognitionAvailable(ctx)
}

/** One listening session with the phone's speech engine. Words appear as you speak. */
class Listener(
    private val ctx: Context,
    private val onText: (String) -> Unit,
    private val onEnd: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var sr: SpeechRecognizer? = null
    private var finalText = ""
    private var finished = false
    private var offline = Store.settings.preferOffline
    private var maxMs = 0L

    fun start(maxMillis: Long = 0) { maxMs = maxMillis; begin() }

    private fun begin() {
        val r = SpeechRecognizer.createSpeechRecognizer(ctx); sr = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { level = rmsdB }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                if (finished) return
                // the offline engine said no (no pack for this language): try once more the normal way
                if (offline && finalText.isBlank() && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && error != SpeechRecognizer.ERROR_NO_MATCH &&
                    error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT && error != SpeechRecognizer.ERROR_CLIENT) {
                    offline = false; release(); Handler(Looper.getMainLooper()).postDelayed({ if (!finished) begin() }, 450); return
                }
                finished = true
                val code = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no-speech"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "not-allowed"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "network"
                    SpeechRecognizer.ERROR_CLIENT -> "aborted"
                    else -> "error $error"
                }
                if (finalText.isNotBlank()) onEnd(finalText.trim()) else onError(code)
                release()
            }
            override fun onResults(results: Bundle?) {
                if (finished) return
                finished = true
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: finalText
                onEnd(t.trim()); release()
            }
            override fun onPartialResults(partial: Bundle?) {
                val t = partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                if (t.isNotBlank()) { finalText = t; onText(t) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Store.settings.lang)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        if (offline) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        r.startListening(i)
        if (maxMs > 0) { val me = r; Handler(Looper.getMainLooper()).postDelayed({ if (sr === me) stop() }, maxMs) }
    }

    var level = 0f
    fun stop() { runCatching { sr?.stopListening() } }
    fun cancel() { finished = true; release() }
    private fun release() { runCatching { sr?.destroy() }; sr = null }
}
