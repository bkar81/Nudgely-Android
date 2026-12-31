package dev.bkar81.nudgely

// Nudgely · © BYK. All Rights Reserved. Contact bkar.dev@gmail.com for permission to reuse.
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import dev.bkar81.nudgely.alerts.Alarms
import dev.bkar81.nudgely.alerts.Alerts
import dev.bkar81.nudgely.data.Store
import kotlinx.coroutines.flow.MutableSharedFlow

class Toast(val msg: String, val undo: (() -> Unit)? = null, val moreLabel: String? = null, val more: (() -> Unit)? = null)

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ctx = applicationContext
        Store.init(this)
        dev.bkar81.nudgely.data.Extras.alertsFrom()   // reminders made before this keep their one alert
        Alerts.channel(this)
        SyncCtl.periodic(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { visible++ }
            override fun onActivityStopped(a: Activity) { visible-- }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        Alarms.rescheduleAll(this)
        dev.bkar81.nudgely.brief.Briefing.channel(this)
        dev.bkar81.nudgely.brief.Briefing.schedule(this)
        dev.bkar81.nudgely.data.Extras.tidy()
        dev.bkar81.nudgely.voice.SpeechText.rules = dev.bkar81.nudgely.data.Extras.sayAs()
        Thread { dev.bkar81.nudgely.voice.Neural.cleanOld(this) }.start()
        dev.bkar81.nudgely.places.Places.register(this, force = true)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // the voice engine holds a lot of memory: let it go when the app is in the background
        if (level >= TRIM_MEMORY_UI_HIDDEN && visible == 0) dev.bkar81.nudgely.voice.Neural.release()
    }

    companion object {
        const val VERSION = BuildConfig.VERSION_NAME
        lateinit var ctx: Context
        var visible = 0
        val toasts = MutableSharedFlow<Toast>(extraBufferCapacity = 8)
        /** "brief" / "wrap" when a briefing is due while the app is open */
        val briefs = MutableSharedFlow<String>(extraBufferCapacity = 2)
        fun toast(msg: String, undo: (() -> Unit)? = null) { toasts.tryEmit(Toast(msg, undo)) }

        /** After any change: save, set the alarms again and sync soon. */
        fun changed() {
            Store.save()
            Alarms.rescheduleAll(ctx)
            SyncCtl.schedule(ctx)
            dev.bkar81.nudgely.places.Places.register(ctx)
            dev.bkar81.nudgely.widget.NudgelyWidget.update(ctx)
            if (needsRender()) dev.bkar81.nudgely.voice.VoiceCache.render(ctx)
        }
        private fun needsRender() = Store.settings.voice != "system" || Store.str("noteVoice")?.length ?: 0 > 2
    }
}
