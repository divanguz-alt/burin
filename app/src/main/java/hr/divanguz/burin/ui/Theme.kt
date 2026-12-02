package hr.divanguz.burin.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.model.Palette
import hr.divanguz.burin.model.Palettes

/** The palette as Compose colours; every colour in the UI is read from here. */
@Immutable
data class Pal(
    val paper: Color,
    val ink: Color,
    val ink2: Color,
    val rule: Color,
    val accent: Color,
    val rain: Color,
    val area: Color,
    val iconA: Color,
    val iconB: Color,
    val iconSun: Color,
    val dark: Boolean,
)

val LocalPal = staticCompositionLocalOf { Palettes.RAIN.toPal() }

fun Palette.toPal() = Pal(
    Color(paper), Color(ink), Color(ink2), Color(rule), Color(accent), Color(rain), Color(area),
    Color(iconA), Color(iconB), Color(iconSun), dark,
)

/** Provides [target], cross-fading every colour when the weather (or the place) changes. */
@Composable
fun PalProvider(target: Palette, content: @Composable () -> Unit) = PalProvider(target.toPal(), false, content)

/** [immediate] follows the target frame by frame (a swipe drives it); otherwise colours fade in 450 ms. */
@Composable
fun PalProvider(t: Pal, immediate: Boolean, content: @Composable () -> Unit) {
    val spec: AnimationSpec<Color> = if (immediate) snap() else tween(450)
    @Composable fun a(c: Color) = animateColorAsState(c, spec, label = "pal").value
    val pal = Pal(a(t.paper), a(t.ink), a(t.ink2), a(t.rule), a(t.accent), a(t.rain), a(t.area), a(t.iconA), a(t.iconB), a(t.iconSun), t.dark)
    CompositionLocalProvider(LocalPal provides pal, content = content)
}

/** Between two palettes, [f] 0–1; used while swiping between places. */
fun Pal.mix(o: Pal, f: Float) = Pal(
    lerp(paper, o.paper, f), lerp(ink, o.ink, f), lerp(ink2, o.ink2, f), lerp(rule, o.rule, f), lerp(accent, o.accent, f),
    lerp(rain, o.rain, f), lerp(area, o.area, f), lerp(iconA, o.iconA, f), lerp(iconB, o.iconB, f), lerp(iconSun, o.iconSun, f),
    if (f < 0.5f) dark else o.dark,
)

/**
 * Type: the phone's own font only (follows One UI's font setting), weights from FontWeight, tabular
 * figures so numbers don't jump.
 */
object Type {
    fun of(size: TextUnit, weight: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lineHeight: TextUnit = TextUnit.Unspecified) =
        TextStyle(fontSize = size, fontWeight = weight, color = color, lineHeight = lineHeight, fontFeatureSettings = "tnum")

    val small = 13.sp
    val body = 15.sp
}
