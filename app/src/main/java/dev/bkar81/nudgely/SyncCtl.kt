package dev.bkar81.nudgely

// Nudgely · © BYK. All Rights Reserved.
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.mutableStateOf
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.bkar81.nudgely.alerts.Alarms
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.google.ApiError
import dev.bkar81.nudgely.google.Google
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** The sync chip at the top, and the background sync. Offline first: everything is saved here and goes up when it can. */
object SyncCtl {
    /** "" = not connected, on, off (offline), busy, err */
    val state = mutableStateOf("" to "Connect Google")
    private val scope = MainScope()
    private var debounce: Job? = null

    fun online(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun agoTxt(t: Long): String { val m = Math.round((System.currentTimeMillis() - t) / 60000.0); return if (m < 1) "just now" else if (m < 60) "$m min ago" else "${Math.round(m / 60.0)} h ago" }

    fun idle(ctx: Context) {
        val last = Store.long("lastSync")
        state.value = when {
            !Google.wasConnected() -> "" to "Connect Google"
            !online(ctx) -> "off" to "Offline"
            else -> "on" to (if (last > 0) "Synced " + agoTxt(last) else "Synced")
        }
    }

    fun schedule(ctx: Context) {
        idle(ctx)
        if (!Google.wasConnected()) return
        debounce?.cancel()
        debounce = scope.launch { delay(800); sync(ctx, false) }
        // if the app closes before this runs (or there's no internet), WorkManager sends it when it can
        WorkManager.getInstance(ctx).enqueueUniqueWork("push", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>().setInitialDelay(20, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    fun periodic(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("pull", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    private var running = false
    /** Runs on the main thread; Google calls go to IO inside. */
    suspend fun sync(ctx: Context, manual: Boolean): Boolean {
        if (!Google.wasConnected()) { idle(ctx); if (manual) App.toast("Connect Google in Settings first"); return false }
        if (!online(ctx)) {
            idle(ctx)
            if (manual) App.toast("You\u2019re offline. " + if (Store.pendingCount() > 0) "${Store.pendingCount()} changes are saved here and will sync when you\u2019re back online." else "Everything is saved on this phone.")
            return false
        }
        if (running) return false
        running = true
        state.value = "busy" to "Syncing\u2026"
        return try {
            val r = Google.sync(ctx)
            Store.putLong("lastSync", System.currentTimeMillis())
            if (Store.str("gname") == null) Google.profile(ctx)?.let { (n, _) -> if (n.isNotEmpty()) Store.putStr("gname", n) }
            idle(ctx); Alarms.rescheduleAll(ctx); Store.bump()
            if (r.added.isNotEmpty()) App.toast("New shared list: " + r.added.joinToString(", "))
            else if (r.removed.isNotEmpty()) App.toast("No longer shared with you: " + r.removed.joinToString(", "))
            if (manual) App.toast("Synced")
            true
        } catch (e: ApiError) {
            state.value = if (e.code == 401) "err" to "Reconnect" else "err" to "Sync failed"
            if (manual) App.toast(if (e.code == 401) "Google sign-in has ended. Tap Reconnect." else "Sync failed: ${e.message}")
            false
        } catch (e: Exception) {
            idle(ctx); if (manual) App.toast("Sync failed: ${e.message ?: "no connection"}"); false
        } finally { running = false }
    }

    fun syncNow(ctx: Context, manual: Boolean = false) { scope.launch { sync(ctx, manual) } }
}

class SyncWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        Store.init(applicationContext)
        if (!Google.wasConnected()) return@withContext Result.success()
        if (SyncCtl.sync(applicationContext, false)) Result.success() else if (runAttemptCount < 3) Result.retry() else Result.success()
    }
}
