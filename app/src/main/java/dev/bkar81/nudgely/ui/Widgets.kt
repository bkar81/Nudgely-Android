package dev.bkar81.nudgely.ui

// Nudgely · building blocks · © BYK. All Rights Reserved.
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.nudgely.data.Cat
import dev.bkar81.nudgely.data.Note
import dev.bkar81.nudgely.data.Store

@Composable
fun Ico(name: String, size: Dp = 22.dp, tint: Color = pal.text, modifier: Modifier = Modifier) =
    Icon(icon(name), contentDescription = null, tint = tint, modifier = modifier.size(size))

@Composable
fun MascotImg(size: Dp, modifier: Modifier = Modifier) = Image(Mascot, contentDescription = null, modifier = modifier.size(size))

@Composable
fun CardBox(modifier: Modifier = Modifier, pad: Dp = 16.dp, content: @Composable () -> Unit) {
    Column(modifier
        .fillMaxWidth()
        .shadow(if (pal.dark) 0.dp else 6.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x33BE5F28), spotColor = Color(0x33BE5F28))
        .clip(RoundedCornerShape(22.dp)).background(pal.card).border(1.dp, pal.line, RoundedCornerShape(22.dp)).padding(pad)) { content() }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
    if (text.isEmpty()) return
    Text(text, modifier.clip(RoundedCornerShape(99.dp)).background(pal.bg2).padding(horizontal = 9.dp, vertical = 2.dp), color = pal.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

@Composable
fun PrimaryBtn(text: String, icon: String? = null, small: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick, modifier.heightIn(min = if (small) 38.dp else 46.dp), enabled = enabled, shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = pal.p, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = if (small) 12.dp else 18.dp, vertical = 6.dp)) {
        if (icon != null) { Ico(icon, 18.dp, Color.White); Spacer(Modifier.width(6.dp)) }
        Text(text, fontWeight = FontWeight.Bold, fontSize = if (small) 14.sp else 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
fun GhostBtn(text: String, icon: String? = null, danger: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = if (danger) pal.warn else pal.pText
    OutlinedButton(onClick, modifier.heightIn(min = 40.dp), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, if (danger) pal.warn.copy(alpha = .5f) else pal.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c, containerColor = pal.card), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        if (icon != null) { Ico(icon, 18.dp, c); Spacer(Modifier.width(6.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
fun RoundBtn(icon: String, desc: String, size: Dp = 42.dp, tint: Color = pal.text, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(pal.card).border(1.dp, pal.line, CircleShape).clickable(onClickLabel = desc, onClick = onClick), contentAlignment = Alignment.Center) {
        Ico(icon, 20.dp, tint)
    }
}

@Composable
fun PrioDot(n: Note) {
    if (n.prio == 0) return
    val c = when (n.prio) { 3 -> pal.warn; 2 -> Color(0xFFE0A21B); else -> Color(0xFF6BA6E0) }
    Box(Modifier.padding(end = 6.dp).size(9.dp).clip(CircleShape).background(c))
}

@Composable
fun ListTag(l: Cat) {
    if (l.def) return
    val c = hex(l.color)
    Row(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(99.dp)).background(c.copy(alpha = .14f)).padding(horizontal = 7.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(if (Store.sharedList(l)) "people" else l.icon, 12.dp, c); Spacer(Modifier.width(3.dp))
        Text(l.name, color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
    }
}

@Composable
fun Nothing(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MascotImg(64.dp); Spacer(Modifier.height(6.dp))
        Text(title, fontWeight = FontWeight.Bold, color = pal.text, fontSize = 16.sp)
        Text(text, color = pal.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun Pill(text: String, icon: String, tone: String = "p") {
    val (bg, fg) = when (tone) { "warn" -> pal.warnSoft to pal.warn; "grey" -> pal.bg2 to pal.muted; else -> pal.pSoft to pal.pText }
    Row(Modifier.padding(3.dp).clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(icon, 15.dp, fg); Spacer(Modifier.width(5.dp)); Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Section(title: String) = Text(title.uppercase(), color = pal.pText, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))

@Composable
fun Toggle(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = pal.text, fontSize = 15.sp)
            if (sub.isNotEmpty()) Text(sub, color = pal.muted, fontSize = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = pal.p, checkedThumbColor = Color.White, uncheckedTrackColor = pal.bg2, uncheckedBorderColor = pal.line, uncheckedThumbColor = pal.muted))
    }
}

/** A labelled drop-down. */
@Composable
fun <T> Select(label: String, options: List<Pair<T, String>>, value: T, modifier: Modifier = Modifier, onChange: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier.padding(vertical = 4.dp)) {
        if (label.isNotEmpty()) Text(label, color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
        Box {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(pal.card).border(1.5.dp, pal.line, RoundedCornerShape(14.dp))
                .clickable { open = true }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(options.firstOrNull { it.first == value }?.second ?: value.toString(), color = pal.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Ico("chev", 16.dp, pal.muted, Modifier.rotate(90f))
            }
            DropdownMenu(open, { open = false }, containerColor = pal.card) {
                options.forEach { (v, t) -> DropdownMenuItem(text = { Text(t + if (v == value) "  \u2713" else "", color = pal.text) }, onClick = { open = false; onChange(v) }) }
            }
        }
    }
}


@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, placeholder: String = "", singleLine: Boolean = true, minLines: Int = 3, modifier: Modifier = Modifier,
          keyboard: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default) {
    Column(modifier.padding(vertical = 4.dp)) {
        if (label.isNotEmpty()) Text(label, color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = singleLine, minLines = if (singleLine) 1 else minLines, keyboardOptions = keyboard,
            placeholder = { Text(placeholder, color = pal.muted) }, shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = pal.p, unfocusedBorderColor = pal.line, focusedContainerColor = pal.card, unfocusedContainerColor = pal.card,
                focusedTextColor = pal.text, unfocusedTextColor = pal.text, cursorColor = pal.p))
    }
}

@Composable
fun Seg(options: List<Triple<String, String, String>>, value: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(pal.bg2).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (k, ic, t) ->
            val on = k == value
            Row(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(11.dp)).background(if (on) pal.card else Color.Transparent).clickable { onChange(k) }.padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Ico(ic, 16.dp, if (on) pal.pText else pal.muted); Spacer(Modifier.width(5.dp))
                Text(t, color = if (on) pal.text else pal.muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Flow(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.Start) { content() }

@Composable
fun LinkBtn(text: String, onClick: () -> Unit) = TextButton(onClick) { Text(text, color = pal.pText, fontWeight = FontWeight.SemiBold) }

@Composable
fun BigMic(size: Dp = 128.dp, onClick: () -> Unit) {
    Box(Modifier.size(size + 28.dp).clip(CircleShape).background(pal.p.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).shadow(14.dp, CircleShape, spotColor = pal.p).clip(CircleShape)
            .background(Brush.radialGradient(listOf(pal.p1, pal.p2))).clickable(onClickLabel = "Tap and speak", onClick = onClick), contentAlignment = Alignment.Center) {
            Ico("mic", size * 0.42f, Color.White)
        }
    }
}

/** Alerts like a calendar: "At the time" always, plus any number of early ones, each with an × to remove it. */
@Composable
fun AlertsEditor(label: String, list: List<Int>, atTime: Boolean = true, onChange: (List<Int>) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    val txt = dev.bkar81.nudgely.logic.AlertText
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (label.isNotEmpty()) Text(label, color = pal.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 2.dp))
        if (atTime) AlertLine(true, "At the time", null)
        list.sorted().forEachIndexed { i, m -> AlertLine(!atTime && i == 0, txt.label(m)) { onChange(list - m) } }
        Box {
            Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp)).clickable { menu = true }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(32.dp)) { Ico("plus", 18.dp, pal.pText) }
                Text("Add alert", color = pal.pText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            DropdownMenu(menu, { menu = false }, containerColor = pal.card) {
                txt.PRESETS.filter { it !in list }.forEach { m ->
                    DropdownMenuItem(text = { Text(txt.label(m), color = pal.text) }, onClick = { menu = false; onChange(dev.bkar81.nudgely.data.Extras.clean(list + m)) })
                }
                DropdownMenuItem(text = { Text("Custom\u2026", color = pal.pText, fontWeight = FontWeight.SemiBold) }, onClick = { menu = false; custom = true })
            }
        }
    }
    if (custom) {
        var num by remember { mutableStateOf("2") }
        var unit by remember { mutableStateOf(60) }
        val k = num.toIntOrNull() ?: 0
        val mins = k * unit
        androidx.compose.material3.AlertDialog(onDismissRequest = { custom = false }, containerColor = pal.card,
            title = { Text("Custom alert", color = pal.text, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        Field("How long before", num, { v -> num = v.filter { it.isDigit() }.take(3) }, "2", modifier = Modifier.weight(1f),
                            keyboard = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                        Select("", txt.UNITS, unit, Modifier.weight(1.2f)) { unit = it }
                    }
                    Text(if (mins in 1..(52 * 7 * 1440)) txt.label(mins) else "Type a number from 1", color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = { TextButton({ if (mins in 1..(52 * 7 * 1440)) { custom = false; onChange(dev.bkar81.nudgely.data.Extras.clean(list + mins)) } }) { Text("Add", color = pal.pText, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ custom = false }) { Text("Cancel", color = pal.muted) } })
    }
}

@Composable
private fun AlertLine(first: Boolean, t: String, remove: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(32.dp)) { if (first) Ico("bell", 20.dp, pal.muted) }
        Text(t, color = pal.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (remove != null) RoundBtn("x", "Remove $t", 40.dp, pal.muted) { remove() }
    }
}
