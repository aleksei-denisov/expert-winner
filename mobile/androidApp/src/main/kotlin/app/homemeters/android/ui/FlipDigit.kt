package app.homemeters.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * One split-flap digit (docs/heating-screens.md, "Движение"). A cell is two static halves plus two flaps:
 * the top flap falls 0 → -90°, then the bottom flap lands 90° → 0°. A new reading rolls through every
 * value in between (counting up, like a real counter); cells start one after another, left to right.
 * With system animations off the digit just changes.
 */
@Composable
fun FlipDigit(
    digit: Int,
    bg: Color,
    ink: Color,
    width: Dp,
    height: Dp,
    fontSize: TextUnit,
    index: Int = 0,
    split: Color = Color.Black,
    radius: Dp = 6.dp,
) {
    val reduced = rememberReducedMotion()
    var shown by remember { mutableStateOf(if (reduced) digit else 0) }
    var next by remember { mutableStateOf(shown) }
    var flipping by remember { mutableStateOf(false) }
    val topFall = remember { Animatable(0f) }
    val bottomLand = remember { Animatable(0f) }

    LaunchedEffect(digit) {
        if (flipping) { shown = next; flipping = false }      // a flip was cut short by a newer reading
        if (reduced) { shown = digit; return@LaunchedEffect }
        if (shown != digit) delay(index * 40L)
        while (shown != digit) {
            val n = (shown + 1) % 10
            val speed = if ((digit - shown + 10) % 10 > 5) 0.65f else 1f
            next = n
            flipping = true
            topFall.snapTo(0f)
            bottomLand.snapTo(0f)
            topFall.animateTo(1f, tween((60 * speed).toInt(), easing = CubicBezierEasing(.55f, 0f, 1f, .45f)))
            bottomLand.animateTo(1f, tween((75 * speed).toInt(), easing = CubicBezierEasing(0f, .55f, .45f, 1f)))
            shown = n
            flipping = false
        }
    }

    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontFamily = Unbounded, fontSize = fontSize, fontWeight = FontWeight.SemiBold)
    val topShape = RoundedCornerShape(topStart = radius, topEnd = radius)
    val bottomShape = RoundedCornerShape(bottomStart = radius, bottomEnd = radius)

    @Composable
    fun Half(d: Int, top: Boolean, rotation: Float = 0f) {
        Canvas(
            Modifier
                .size(width, height / 2)
                .graphicsLayer {
                    rotationX = rotation
                    transformOrigin = TransformOrigin(0.5f, if (top) 1f else 0f)
                    cameraDistance = 14f * density
                }
                .clip(if (top) topShape else bottomShape),
        ) {
            drawRect(bg)
            val layout = measurer.measure(d.toString(), style)
            val x = (size.width - layout.size.width) / 2
            val y = (size.height * 2 - layout.size.height) / 2 - if (top) 0f else size.height
            clipRect { drawText(layout, color = ink, topLeft = Offset(x, y)) }
        }
    }

    Box(Modifier.size(width, height)) {
        Box(Modifier.align(Alignment.TopStart)) { Half(if (flipping) next else shown, top = true) }
        Box(Modifier.align(Alignment.BottomStart)) { Half(shown, top = false) }
        if (flipping) {
            if (topFall.value < 1f) {
                Box(Modifier.align(Alignment.TopStart)) { Half(shown, top = true, rotation = -90f * topFall.value) }
            } else {
                Box(Modifier.align(Alignment.BottomStart)) { Half(next, top = false, rotation = 90f * (1f - bottomLand.value)) }
            }
        }
        Box(Modifier.align(Alignment.Center).size(width, 2.dp).clip(RoundedCornerShape(1.dp))) {
            Canvas(Modifier.size(width, 2.dp)) { drawRect(split) }
        }
    }
}
