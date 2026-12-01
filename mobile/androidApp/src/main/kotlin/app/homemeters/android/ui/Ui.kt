package app.homemeters.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/* Formatting helpers, mirrors the web app's fmt/eur (ru-RU, tabular numbers). */

private val fmtSymbols = DecimalFormatSymbols(Locale.GERMAN).apply {
    groupingSeparator = ' ' // ru-RU uses narrow nbsp; plain space is fine on Android
    decimalSeparator = ','
}

private val fmtInt = DecimalFormat("#,##0", fmtSymbols)
private val fmt1 = DecimalFormat("#,##0.0", fmtSymbols)
private val fmt2 = DecimalFormat("#,##0.00", fmtSymbols)
private val fmt3 = DecimalFormat("#,##0.000", fmtSymbols)

fun fmt(n: Double, d: Int = 0): String {
    val v = if (n.isFinite()) n else 0.0
    return when (d) {
        0 -> fmtInt.format(v)
        1 -> fmt1.format(v)
        2 -> fmt2.format(v)
        else -> fmt3.format(v)
    }
}

fun eur(n: Double, d: Int = 0): String = fmt(n, d) + " €"

/** Web `parseNum`: trims, strips spaces, accepts comma as decimal separator. */
fun parseNum(v: String?): Double? {
    if (v == null) return null
    val s = v.trim().replace(" ", "").replace(',', '.')
    if (s.isEmpty()) return null
    return s.toDoubleOrNull()?.takeIf { it.isFinite() }
}

/* Small reusable building blocks shared by all screens. */

/** The white card ("plate") under the hero band. */
@Composable
fun Plate(
    modifier: Modifier = Modifier,
    dark: Boolean,
    title: String? = null,
    content: @Composable () -> Unit,
) {
    // Plates fade in and rise a little the first time they appear.
    val reduced = rememberReducedMotion()
    val appear = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(motionMs(reduced, 480), easing = AppEase)) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 14.dp.toPx()
            }
            .background(if (dark) C.dPlate else C.plate, RoundedCornerShape(8.dp))
            .padding(16.dp),
    ) {
        if (title != null) {
            Text(
                title,
                color = if (dark) C.dPlateInk else C.plateInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
            )
            Box(Modifier.padding(bottom = 10.dp))
        }
        content()
    }
}

/** Typenschild row: label left, value right (the meter's type plate). */
@Composable
fun TpRow(
    label: String,
    value: String,
    sub: String = "",
    alert: Boolean = false,
    dark: Boolean = false,
) {
    val ink = if (dark) C.dPlateInk else C.plateInk
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = ink, fontSize = 15.sp, lineHeight = 20.sp)
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    color = if (alert) (if (dark) C.dBad else C.bad) else (if (dark) C.dPlateMute else C.plateMute),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                )
            }
        }
        Text(
            value,
            color = if (alert) (if (dark) C.dBad else C.bad) else ink,
            fontSize = 21.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Right,
        )
    }
}

/** Simple status toast, mirrors #status above the bottom bar. */
@Composable
fun StatusToast(text: String, kind: String, dark: Boolean, actionLabel: String? = null, onAction: () -> Unit = {}) {
    if (text.isEmpty()) return
    val bg = when (kind) {
        "err" -> if (dark) C.dBad else C.bad
        "wait" -> Color(0xFF2B2E30)
        else -> if (dark) C.dPlateInk else Color.Black
    }
    val fg = if (kind == "err" || kind == "ok") (if (dark && kind == "err") Color.Black else Color.White) else (if (dark) Color.Black else Color.White)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .background(bg, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = fg, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
        if (actionLabel != null) {
            Box(Modifier.padding(start = 8.dp)) {
                androidx.compose.material3.TextButton(onClick = onAction) {
                    Text(actionLabel, color = fg, fontSize = 14.sp)
                }
            }
        }
    }
}
