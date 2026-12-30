package dev.bkar81.nudgely

// Nudgely · debug only: draws the real home screen widget layout so it can be photographed · © BYK. All Rights Reserved.
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.bkar81.nudgely.data.Store
import dev.bkar81.nudgely.widget.NudgelyWidget

class WidgetPreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        val d = resources.displayMetrics.density
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding((16 * d).toInt(), (120 * d).toInt(), (16 * d).toInt(), 0)
            setBackgroundColor(Color.parseColor("#3D5A80")) }
        col.addView(TextView(this).apply { text = "Home screen"; setTextColor(Color.WHITE); textSize = 14f; setPadding(0, 0, 0, (12 * d).toInt()) })
        val host = FrameLayout(this)
        host.addView(NudgelyWidget.views(this).apply(this, host), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (76 * d).toInt()))
        col.addView(host, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (76 * d).toInt()))
        setContentView(col)
    }
}
