package com.keepsakeai.metermate.core

import android.app.Activity
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalContext
import com.keepsakeai.metermate.ui.components.GlassToggle
import com.keepsakeai.metermate.ui.components.Pill
import com.keepsakeai.metermate.ui.theme.Palettes
import com.keepsakeai.metermate.ui.theme.ThemeMode
import com.keepsakeai.metermate.ui.theme.ThemeStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.keepsakeai.metermate.ui.components.AuroraBackground
import com.keepsakeai.metermate.ui.components.Badge
import com.keepsakeai.metermate.ui.components.FlowHeader
import com.keepsakeai.metermate.ui.components.GlassCard
import com.keepsakeai.metermate.ui.components.GlassField
import com.keepsakeai.metermate.ui.components.SectionLabel
import com.keepsakeai.metermate.ui.theme.Flow
import com.keepsakeai.metermate.ui.theme.Gap
import com.keepsakeai.metermate.ui.theme.LocalFlow
import com.keepsakeai.metermate.ui.theme.MindSpaceTheme
import com.keepsakeai.metermate.ui.theme.Ts

/** Status colours, fixed across palettes. */
object Look {
    val good = Flow.Emerald
    val warn = Flow.Amber
    val bad = Flow.Rose
}

/**
 * Meter Mate's look (palettes, glass, type, aurora backdrop). The palette and light/dark choice are saved in
 * this app and picked in its Look settings.
 * [defaultPalette] is the look the app starts with.
 */
@Composable
fun LookTheme(defaultPalette: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { ThemeStore.load(context, defaultPalette); 0 }
    MindSpaceTheme {
        // Status and navigation bar icons follow the app's light/dark, not the phone's.
        val dark = LocalFlow.current.dark
        val view = LocalView.current
        SideEffect {
            (view.context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        AuroraBackground {
            CompositionLocalProvider(LocalContentColor provides LocalFlow.current.text) { content() }
        }
    }
}

/** This app's own look: palette, light/dark and festival touches, in Settings. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LookPicker() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(Gap.s)) {
        Text("Palette", fontSize = Ts.meta, color = LocalFlow.current.muted, modifier = Modifier.padding(start = Gap.xs))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Gap.s), verticalArrangement = Arrangement.spacedBy(Gap.s)) {
            Palettes.all.forEach { p -> Pill(p.name, ThemeStore.palette.id == p.id, { ThemeStore.setPalette(context, p) }) }
        }
        Text("Light or dark", fontSize = Ts.meta, color = LocalFlow.current.muted, modifier = Modifier.padding(start = Gap.xs, top = Gap.s))
        Row(horizontalArrangement = Arrangement.spacedBy(Gap.s)) {
            ThemeMode.entries.forEach { m -> Pill(m.label, ThemeStore.mode == m, { ThemeStore.setMode(context, m) }) }
        }
        GlassToggle("Festival touches", ThemeStore.festive, { ThemeStore.setFestive(context, !ThemeStore.festive) }, Modifier.fillMaxWidth().padding(top = Gap.s))
    }
}

/** Screen header led by this app's own logo [mark]. */
@Composable
fun CompanionHeader(eyebrow: String, title: String, mark: @Composable () -> Unit, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    FlowHeader(eyebrow = eyebrow, title = title, modifier = modifier.padding(top = Gap.l), leading = mark, trailing = trailing)
}

/** A frosted glass card. */
@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(modifier.fillMaxWidth(), onClick = onClick, content = content)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    SectionLabel(text, modifier.padding(top = Gap.xl, bottom = Gap.s))
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Text(text, modifier, fontSize = Ts.meta, color = if (color == Color.Unspecified) LocalFlow.current.muted else color)
}

/** A small tinted label like "12 days" or "Ended". */
@Composable
fun Chip(text: String, color: Color) = Badge(text, color)

/** A labelled glass text field. */
@Composable
fun LabeledField(
    label: String, value: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false, singleLine: Boolean = true, onChange: (String) -> Unit,
) {
    Column(modifier) {
        Text(label, fontSize = Ts.meta, color = LocalFlow.current.muted, modifier = Modifier.padding(start = Gap.m, bottom = Gap.xs))
        GlassField(
            value, onChange, placeholder = "", modifier = Modifier.fillMaxWidth(), singleLine = singleLine, minLines = if (singleLine) 1 else 3,
            keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboard),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        )
    }
}
