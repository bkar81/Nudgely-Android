package dev.bkar81.nudgely.widget

// Nudgely · home screen widget: tap the mic and speak, see what's next · © BYK. All Rights Reserved.
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import dev.bkar81.nudgely.MainActivity
import dev.bkar81.nudgely.R
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.logic.DAYMS
import dev.bkar81.nudgely.logic.Logic
import dev.bkar81.nudgely.logic.Parser

class NudgelyWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        Store.init(ctx.applicationContext)
        ids.forEach { m.updateAppWidget(it, views(ctx)) }
    }

    companion object {
        fun update(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx) ?: return
            val ids = runCatching { m.getAppWidgetIds(ComponentName(ctx, NudgelyWidget::class.java)) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            val v = views(ctx); ids.forEach { runCatching { m.updateAppWidget(it, v) } }
        }

        /** What the widget shows: the next reminder and how many are left today. */
        fun views(ctx: Context): RemoteViews {
            val now = System.currentTimeMillis(); val end = Parser.sod(now) + DAYMS
            val open = Store.notes.filter { !it.done && it.due != null }
            val next = open.filter { it.due!! >= now - 60_000 }.minByOrNull { it.due!! }
            val late = open.count { it.due!! < now - 60_000 }
            val left = open.count { it.due!! < end }
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            v.setTextViewText(R.id.w_label, if (next != null) "NEXT \u00b7 " + Logic.dayLabel(next.due!!).uppercase() else "NUDGELY")
            v.setTextViewText(R.id.w_title, next?.title ?: "Nothing coming up")
            v.setTextViewText(R.id.w_sub, when {
                next != null -> Logic.fmtTime(next.due!!) + " \u00b7 " + Logic.relTxt(next.due!!) + (if (late > 0) " \u00b7 $late overdue" else "")
                late > 0 -> "$late overdue"
                else -> "Tap the mic and speak"
            })
            v.setTextViewText(R.id.w_count, if (left > 0) "$left" else "\u2713")
            val mic = PendingIntent.getActivity(ctx, 9101, Intent(ctx, MainActivity::class.java).putExtra("listen", true).setData(Uri.parse("nudgely://listen"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val open1 = PendingIntent.getActivity(ctx, 9102, Intent(ctx, MainActivity::class.java).setData(Uri.parse("nudgely://open"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.w_mic, mic)
            v.setOnClickPendingIntent(R.id.w_body, open1)
            return v
        }
    }
}
