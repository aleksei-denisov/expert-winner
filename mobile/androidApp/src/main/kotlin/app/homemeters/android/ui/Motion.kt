package app.homemeters.android.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/*
 * One motion language for the whole app:
 *  - screens and plates arrive with a short fade and rise (FastOutSlowIn, ~450 ms);
 *  - numbers count up from zero, bars and house floors grow from their base;
 *  - taps press the control down a few percent.
 * Every motion collapses to zero duration when the system animations are off.
 */

/** True when the phone's animations are turned off (Developer options / accessibility). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Authored duration in ms, or 0 under reduced motion so the change snaps. */
fun motionMs(reduced: Boolean, ms: Int): Int = if (reduced) 0 else ms

/** Shared easing for the app's entrances. */
val AppEase = FastOutSlowInEasing

/**
 * A number that counts up from zero the first time it is shown, and glides to
 * new values afterwards. [content] receives the formatted, in-between value.
 */
@Composable
fun AnimatedNumber(
    value: Double,
    format: (Double) -> String,
    animate: Boolean = true,
    content: @Composable (String) -> Unit,
) {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced || !animate) value.toFloat() else 0f) }
    LaunchedEffect(value) {
        progress.animateTo(value.toFloat(), tween(durationMillis = motionMs(reduced || !animate, 900), easing = AppEase))
    }
    content(format(progress.value.toDouble()))
}
