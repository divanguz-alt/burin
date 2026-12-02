package hr.divanguz.burin.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Motion is on unless the phone's "Remove animations" (animator duration scale 0) is set. Checked by
 * hand: with motion off nothing loops and one-shot animations jump to their end.
 */
val LocalMotion = staticCompositionLocalOf { true }

fun motionOn(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

private val STILL = mutableFloatStateOf(0f)

/**
 * Seconds that loop over [period]; read the value only inside draw lambdas so a frame redraws without
 * recomposing. With motion off it stays at 0, the static picture.
 */
@Composable
fun loopSeconds(period: Float = 120f): State<Float> {
    if (!LocalMotion.current) return remember { STILL }
    val t = rememberInfiniteTransition(label = "loop")
    return t.animateFloat(0f, period, infiniteRepeatable(tween((period * 1000).toInt(), easing = LinearEasing)), label = "t")
}

internal fun clamp01(x: Float) = x.coerceIn(0f, 1f)

/** Ease-out with a slight overshoot, for bars that grow. */
internal fun backOut(x: Float): Float {
    val c = 1.3f
    val u = x - 1f
    return 1f + (c + 1f) * u * u * u + c * u * u
}

internal fun easeOut(x: Float): Float = 1f - (1f - x) * (1f - x) * (1f - x)
