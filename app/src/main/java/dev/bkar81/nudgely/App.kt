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
    }

    companion object {
        const val VERSION = BuildConfig.VERSION_NAME
        lateinit var ctx: Context
        var visible = 0
        val toasts = MutableSharedFlow<Toast>(extraBufferCapacity = 8)
        fun toast(msg: String, undo: (() -> Unit)? = null) { toasts.tryEmit(Toast(msg, undo)) }

        /** After any change: save, set the alarms again and sync soon. */
        fun changed() {
            Store.save()
            Alarms.rescheduleAll(ctx)
            SyncCtl.schedule(ctx)
        }
    }
}
