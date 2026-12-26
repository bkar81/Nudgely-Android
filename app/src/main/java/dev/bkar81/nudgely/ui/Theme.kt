package dev.bkar81.nudgely.ui

// Nudgely · look · © BYK. All Rights Reserved.
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp
import dev.bkar81.nudgely.data.Store

class Pal(
    val dark: Boolean, val bg: Color, val bg2: Color, val card: Color, val text: Color, val muted: Color, val line: Color,
    val p: Color, val p1: Color, val p2: Color, val pSoft: Color, val pText: Color,
    val ok: Color, val okSoft: Color, val warn: Color, val warnSoft: Color,
)

val LightPal = Pal(false, Color(0xFFFFF5EE), Color(0xFFFDEBDF), Color(0xFFFFFCFA), Color(0xFF2B1E1A), Color(0xFF7D6A62), Color(0xFFF3E1D6),
    Color(0xFFF26B2B), Color(0xFFFF9A4D), Color(0xFFEE5A24), Color(0xFFFFE9DC), Color(0xFFC4501C),
    Color(0xFF3AA35B), Color(0xFFE5F4E8), Color(0xFFD9442B), Color(0xFFFDE6E0))
val DarkPal = Pal(true, Color(0xFF11141D), Color(0xFF1A1E2B), Color(0xFF1C2131), Color(0xFFF3EEE9), Color(0xFFA39A96), Color(0xFF2A3042),
    Color(0xFFF5862A), Color(0xFFFFA24A), Color(0xFFE86A1A), Color(0xFF3A2A20), Color(0xFFFFA65C),
    Color(0xFF3FC26A), Color(0xFF1E3427), Color(0xFFFF7A5C), Color(0xFF3A1F1A))

val LocalPal = staticCompositionLocalOf { LightPal }
val pal: Pal @Composable get() = LocalPal.current

@Composable
fun isDark(): Boolean {
    Store.rev.intValue
    return when (Store.settings.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
}

@Composable
fun NudgelyTheme(content: @Composable () -> Unit) {
    val d = isDark(); val p = if (d) DarkPal else LightPal
    val cs = if (d) darkColorScheme(primary = p.p, onPrimary = Color.White, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text,
        surfaceVariant = p.bg2, onSurfaceVariant = p.muted, outline = p.line, secondary = p.pText, surfaceContainerHigh = p.card, surfaceContainerLow = p.card,
        surfaceContainer = p.card, surfaceContainerLowest = p.card, surfaceContainerHighest = p.bg2, error = p.warn)
    else lightColorScheme(primary = p.p, onPrimary = Color.White, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text,
        surfaceVariant = p.bg2, onSurfaceVariant = p.muted, outline = p.line, secondary = p.pText, surfaceContainerHigh = p.card, surfaceContainerLow = p.card,
        surfaceContainer = p.card, surfaceContainerLowest = p.card, surfaceContainerHighest = p.bg2, error = p.warn)
    CompositionLocalProvider(LocalPal provides p) { MaterialTheme(colorScheme = cs, content = content) }
}

private val iconCache = HashMap<String, ImageVector>()
fun icon(name: String): ImageVector = iconCache.getOrPut(name) {
    val parts = ICON_PATHS[name] ?: ICON_PATHS.getValue("bell")
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        parts.forEach { p ->
            val nodes = addPathNodes(p.d)
            val draw: ImageVector.Builder.() -> Unit = {
                if (p.fill) addPath(nodes, fill = SolidColor(Color.Black))
                else addPath(nodes, stroke = SolidColor(Color.Black), strokeLineWidth = p.sw, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            }
            if (p.rot != 0f) group(rotate = p.rot, pivotX = 12f, pivotY = 12f) { draw() } else draw()
        }
    }.build()
}

private fun ImageVector.Builder.ring(cx: Float, cy: Float, r: Float) = "M${cx - r},${cy}a$r,$r 0 1 0 ${2 * r},0a$r,$r 0 1 0 ${-2 * r},0z"

/** The orange bell, drawn from the same shapes as the web app's mascot. */
val Mascot: ImageVector by lazy {
    ImageVector.Builder("mascot", 100.dp, 100.dp, 100f, 100f).apply {
        addPath(addPathNodes("M82 20q7 7 0 16M89 13q12 14 0 30"), stroke = SolidColor(Color(0xFFF26B2B)), strokeLineWidth = 5f, strokeLineCap = StrokeCap.Round)
        group(rotate = -10f, pivotX = 50f, pivotY = 55f) {
            addPath(addPathNodes(ring(50f, 15f, 6.5f)), fill = SolidColor(Color(0xFFF26B2B)))
            addPath(addPathNodes("M50 19C31 19 25 34 25 50v11c0 6-6 9-9 13h68c-3-4-9-7-9-13V50c0-16-6-31-25-31z"),
                fill = Brush.verticalGradient(listOf(Color(0xFFFFD25A), Color(0xFFFF8F2E)), startY = 19f, endY = 74f),
                stroke = SolidColor(Color(0xFFE2601F)), strokeLineWidth = 2.5f)
            addPath(addPathNodes("M17,72h66a5,5 0 0 1 5,5v0a5,5 0 0 1 -5,5h-66a5,5 0 0 1 -5,-5v0a5,5 0 0 1 5,-5z"), fill = SolidColor(Color(0xFFF26B2B)))
            addPath(addPathNodes(ring(50f, 88f, 7f)), fill = SolidColor(Color(0xFFE2601F)))
            addPath(addPathNodes("M36 48q5-6 10 0M55 48q5-6 10 0M41 57q9 8 18 0"), stroke = SolidColor(Color(0xFF4A2B1A)), strokeLineWidth = 3.6f, strokeLineCap = StrokeCap.Round)
            addPath(addPathNodes("M33 33q4-7 11-9"), stroke = SolidColor(Color.White), strokeAlpha = 0.7f, strokeLineWidth = 3.5f, strokeLineCap = StrokeCap.Round)
        }
    }.build()
}

fun hex(c: String): Color = runCatching { Color(android.graphics.Color.parseColor(c)) }.getOrDefault(Color(0xFFF26B2B))
