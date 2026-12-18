package com.keepsakeai.metermate.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.keepsakeai.metermate.MeterMath
import com.keepsakeai.metermate.core.CompanionHeader
import com.keepsakeai.metermate.core.MeterMark
import com.keepsakeai.metermate.core.Muted
import com.keepsakeai.metermate.ui.theme.Flow
import com.keepsakeai.metermate.ui.theme.Gap
import com.keepsakeai.metermate.ui.theme.LocalFlow
import com.keepsakeai.metermate.ui.theme.Ts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("today", Icons.Rounded.Speed),
    USAGE("usage", Icons.Rounded.Insights),
    APPLIANCES("appliances", Icons.Rounded.Kitchen),
    BILLS("bills", Icons.Rounded.ReceiptLong),
    SETTINGS("settings", Icons.Rounded.Tune),
}

val dayFmt = SimpleDateFormat("d MMM", Locale.ENGLISH)
val dateFmt = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH)
fun rupees(x: Double) = "₹" + "%,d".format(x.roundToInt())
fun units(x: Double) = "${MeterMath.fmt(if (x >= 20) x.roundToInt().toDouble() else (x * 10).roundToInt() / 10.0)}"
fun ago(ms: Long): String {
    val d = ((System.currentTimeMillis() - ms) / (24L * 3600 * 1000)).toInt()
    return when (d) { 0 -> "today"; 1 -> "yesterday"; else -> "$d days ago" }
}

/** Room at the bottom so the last card clears the dock. */
val DockClearance = 112.dp

/** One tab: the Meter Mate header, then the tab's content in a scrolling column. */
@Composable
fun TabPage(eyebrow: String, title: String, trailing: @Composable RowScope.() -> Unit = {}, content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(Gap.m)) {
        item { CompanionHeader(eyebrow, title, { MeterMark() }, trailing = trailing) }
        content()
        item { Spacer(Modifier.height(DockClearance)) }
    }
}

/** The floating glass dock, as in trove. */
@Composable
fun MeterDock(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalFlow.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth().padding(horizontal = Gap.l, vertical = Gap.m)
            .shadow(20.dp, shape, ambientColor = Color(0x401E293B), spotColor = Color(0x401E293B))
            .clip(shape).background(if (c.dark) Color(0xE6171F34) else Color(0xEBFFFFFF))
            .border(1.dp, c.glassBorder, shape).padding(Gap.s),
    ) {
        Tab.entries.forEach { t ->
            val on = t == selected
            val fg by animateColorAsState(if (on) Flow.Indigo else c.muted, label = "dock")
            Column(
                Modifier.weight(1f).clip(shape)
                    .background(if (on) Flow.Indigo.copy(alpha = if (c.dark) 0.28f else 0.14f) else Color.Transparent)
                    .clickable(remember { MutableInteractionSource() }, null) { onSelect(t) }
                    .padding(vertical = Gap.s),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(21.dp))
                Spacer(Modifier.height(Gap.xxs))
                Text(t.label, fontSize = Ts.caption, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
            }
        }
    }
}

/** A small label and a bold value. */
@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Column(modifier) {
        Muted(label)
        Text(value, fontSize = Ts.lead, fontWeight = FontWeight.Bold, color = if (color == Color.Unspecified) LocalFlow.current.text else color)
    }
}

/** A row of rounded bars, with an optional dashed line (such as the free-limit pace) and labels under them. */
@Composable
fun Bars(
    values: List<Double>, modifier: Modifier = Modifier, line: Double? = null, labels: List<String> = emptyList(),
    highlightLast: Boolean = false, height: androidx.compose.ui.unit.Dp = 130.dp,
) {
    if (values.isEmpty()) return
    val bar = Flow.Indigo
    val soft = Flow.Indigo.copy(alpha = 0.45f)
    val lineColor = Flow.Amber
    val max = maxOf(values.max(), line ?: 0.0, 0.1) * 1.08
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val w = size.width / values.size
            values.forEachIndexed { i, v ->
                val h = (v / max * size.height).toFloat().coerceAtLeast(if (v > 0) 4f else 0f)
                val color = if (highlightLast && i == values.lastIndex) soft else bar
                drawRoundRect(color, Offset(i * w + w * 0.16f, size.height - h), Size(w * 0.68f, h), CornerRadius(8f, 8f))
            }
            line?.let {
                val y = (size.height - it / max * size.height).toFloat()
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            }
        }
        if (labels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = Gap.xs)) {
                labels.forEach { Text(it, Modifier.weight(1f), fontSize = Ts.caption, color = LocalFlow.current.muted, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
}

/** A coloured dot and a short line, for legends and status. */
@Composable
fun Dot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(Gap.s))
        Muted(text)
    }
}

/** A plain text field for dialogs. */
@Composable
fun DialogField(label: String, value: String, keyboard: KeyboardType = KeyboardType.Decimal, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}
