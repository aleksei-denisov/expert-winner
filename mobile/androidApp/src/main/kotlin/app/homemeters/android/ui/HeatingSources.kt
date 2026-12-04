package app.homemeters.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel
import app.homemeters.android.pluralDays
import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.asMeter
import app.homemeters.shared.calc.deliveryCalc
import app.homemeters.shared.calc.energyKwh
import app.homemeters.shared.calc.jaz
import app.homemeters.shared.calc.meterCalc
import app.homemeters.shared.calc.unitsCalc
import app.homemeters.shared.model.HeatingSource
import kotlin.math.cos
import kotlin.math.sin

/*
 * Measuring screens for the heating sources that are not oil (docs/heating-plan.md, phase 3).
 * Each source has its own colour set and its own visual, so it is recognisable at a glance:
 *   gas          — a black drum counter, the tenth in the hero colour (docs/heating-screens.md)
 *   district     — a flowing pipe (the kWh count sits in the pipe)
 *   heat pump    — a 1–6 scale with the JAZ value as a marker
 *   pellets      — a silo whose level is the last stock check
 *   allocators   — a row of radiator fins, one per billing period
 *   other        — the odometer, like electricity and water
 */

// ---------- per-type facts ----------

fun HeatingType.engine(): String = when (this) {
    HeatingType.OIL -> "tank"
    HeatingType.PELLETS -> "delivery"
    HeatingType.ALLOCATORS -> "units"
    else -> "meter"
}

fun HeatingType.unitLabel(): String = when (this) {
    HeatingType.OIL -> "л"
    HeatingType.GAS -> "м³"
    HeatingType.PELLETS -> "кг"
    HeatingType.ALLOCATORS, HeatingType.OTHER -> "ед."
    else -> "кВт·ч"
}

/** kWh per unit: gas uses a typical Brennwert × Zustandszahl, edit it from the bill. */
fun HeatingType.kwhPerUnit(): Double = when (this) {
    HeatingType.OIL -> 10.0
    HeatingType.GAS -> 10.5
    HeatingType.PELLETS -> 4.8
    HeatingType.ALLOCATORS -> 0.0
    else -> 1.0
}

/** A source as it is before the first entry. */
fun defaultHeatingSource(type: HeatingType): HeatingSource = HeatingSource(
    id = type.id,
    type = type.id,
    engine = type.engine(),
    name = type.label,
    unit = type.unitLabel(),
    kwhPerUnit = type.kwhPerUnit(),
    priceUnit = "eur",
    capacity = if (type == HeatingType.PELLETS) 1000.0 else 0.0,
)

/** Colour set per heating type. Light: a tinted page under a saturated hero. Dark: a deep hero. */
fun heatingPalette(type: HeatingType, dark: Boolean): SectionPalette = when (type) {
    HeatingType.GAS -> tone(dark, 0xFF7EC8F0, 0xFF2A1A40, 0xFFE6F4FC, 0xFF2D8BC9, 0xFFB594E0, on = 0xFF0B2233)
    HeatingType.DISTRICT -> tone(dark, 0xFFC2185B, 0xFF3A1714, 0xFFF9E6EE, 0xFFC2185B, 0xFFF07A6E, on = 0xFFFFFFFF)
    HeatingType.HEAT_PUMP -> tone(dark, 0xFF5B4BC4, 0xFF0F3B36, 0xFFECEAF9, 0xFF5B4BC4, 0xFF4FD1BF, on = 0xFFFFFFFF)
    HeatingType.PELLETS -> tone(dark, 0xFFD9A441, 0xFF35291A, 0xFFFBF3E2, 0xFFA8701A, 0xFFD9B27C, on = 0xFF1F1608)
    HeatingType.ALLOCATORS -> tone(dark, 0xFFF08A7E, 0xFF3A1B2A, 0xFFFCEBE8, 0xFFD2574A, 0xFFE88DB4, on = 0xFF2A0F0C)
    HeatingType.OTHER -> tone(dark, 0xFF8A8F98, 0xFF23282C, 0xFFECEDEE, 0xFF5E646D, 0xFFA8B2BA, on = 0xFF111111)
    HeatingType.OIL -> sectionPalette(Section.OIL, dark)
}

private fun tone(dark: Boolean, hero: Long, darkHero: Long, tint: Long, bar: Long, darkBar: Long, on: Long) = SectionPalette(
    hero = Color(if (dark) darkHero else hero),
    on = if (dark) Color.White else Color(on),
    tint = if (dark) C.dPage else Color(tint),
    bar = if (dark) Color(darkBar) else Color(bar),
    navSwatch = Color(hero),
)

// ---------- visuals ----------

/** Pressure dial: 270° sweep, the needle glides to [fraction] (0..1). */
@Composable
fun GaugeDial(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val needle = remember { Animatable(if (reduced) fraction else 0f) }
    LaunchedEffect(fraction) {
        needle.animateTo(fraction.coerceIn(0f, 1f), tween(durationMillis = motionMs(reduced, 1100), easing = AppEase))
    }
    Canvas(modifier) {
        val stroke = 12.dp.toPx()
        val r = size.minDimension / 2 - stroke
        val center = Offset(size.width / 2, size.height / 2)
        val topLeft = Offset(center.x - r, center.y - r)
        val arcSize = Size(2 * r, 2 * r)
        drawArc(
            color.copy(alpha = 0.22f), startAngle = 135f, sweepAngle = 270f, useCenter = false,
            topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color, startAngle = 135f, sweepAngle = 270f * needle.value, useCenter = false,
            topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
        )
        val angle = Math.toRadians((135.0 + 270.0 * needle.value))
        val tip = Offset(
            center.x + ((r - stroke * 1.4f) * cos(angle)).toFloat(),
            center.y + ((r - stroke * 1.4f) * sin(angle)).toFloat(),
        )
        drawLine(color, center, tip, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color, radius = 9.dp.toPx(), center = center)
    }
}

/** A pipe with light running through it. Stops moving under reduced motion. */
@Composable
fun PipeFlow(color: Color, modifier: Modifier = Modifier, pulseOn: Double = 0.0) {
    val reduced = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "pipe")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (reduced) 0f else 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1600, easing = LinearEasing)),
        label = "pipePhase",
    )
    // A new reading sends a slug of heat along the pipe (not on first open).
    val slug = remember { Animatable(1f) }
    var seen by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(pulseOn) {
        val before = seen
        seen = pulseOn
        if (before != null && before != pulseOn && !reduced) {
            slug.snapTo(0f)
            slug.animateTo(1f, tween(1200, easing = androidx.compose.animation.core.CubicBezierEasing(.45f, 0f, .2f, 1f)))
        }
    }
    Canvas(modifier) {
        val h = size.height * 0.42f
        val y = size.height / 2
        drawRoundRect(
            color.copy(alpha = 0.22f),
            topLeft = Offset(0f, y - h / 2),
            size = Size(size.width, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2),
        )
        val dash = 22.dp.toPx()
        val period = dash + 16.dp.toPx()
        var x = -period + phase * period
        while (x < size.width) {
            drawLine(color, Offset(x, y), Offset(x + dash, y), strokeWidth = h * 0.22f, cap = StrokeCap.Round)
            x += period
        }
        if (slug.value < 1f) {
            val w = size.width * 0.12f
            val sx = -w + (size.width + w) * slug.value
            val alpha = (1f - kotlin.math.abs(slug.value - 0.5f) * 2f).coerceIn(0f, 1f).coerceAtLeast(0.15f) * 0.85f
            val pipe = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, y - h / 2, size.width, y + h / 2, androidx.compose.ui.geometry.CornerRadius(h / 2)))
            }
            drawContext.canvas.save()
            drawContext.canvas.clipPath(pipe)
            drawRect(color.copy(alpha = alpha), Offset(sx, y - h / 2), Size(w, h))
            drawContext.canvas.restore()
        }
    }
}

/** A ring that fills to [fraction] (0..1), used for the heat pump's JAZ. */
@Composable
fun ProgressRing(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val sweep = remember { Animatable(if (reduced) fraction else 0f) }
    LaunchedEffect(fraction) {
        sweep.animateTo(fraction.coerceIn(0f, 1f), tween(durationMillis = motionMs(reduced, 1200), easing = AppEase))
    }
    Canvas(modifier) {
        val stroke = 16.dp.toPx()
        val r = size.minDimension / 2 - stroke
        val topLeft = Offset(size.width / 2 - r, size.height / 2 - r)
        val arcSize = Size(2 * r, 2 * r)
        drawArc(color.copy(alpha = 0.22f), -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        drawArc(color, -90f, 360f * sweep.value, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/**
 * Gas: a black drum counter. Five whole digits, then the tenth in the hero colour (docs/heating-screens.md).
 * Cells are a little smaller than the prototype so five digits and the tenth fit a 360 dp phone.
 */
@Composable
fun GasDrum(value: Double, colors: SectionPalette, unit: String) {
    val text = String.format(java.util.Locale.US, "%.1f", value.coerceAtLeast(0.0))
    val whole = text.substringBefore('.').padStart(5, '0').takeLast(5)
    val tenth = text.substringAfter('.').take(1)
    Row(
        Modifier
            .background(Color.Black, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        whole.forEachIndexed { i, ch -> DrumDigit(ch, i, bg = Color(0xFF1F2326), ink = Color.White, split = Color.Black) }
        Text(",", color = Color.White, fontFamily = Unbounded, fontSize = 36.sp, modifier = Modifier.padding(horizontal = 2.dp))
        DrumDigit(tenth.firstOrNull() ?: '0', 5, bg = colors.hero, ink = colors.on, split = Color(0xFF0B2233))
    }
}

@Composable
private fun DrumDigit(d: Char, index: Int, bg: Color, ink: Color, split: Color) {
    FlipDigit(digit = d.digitToInt(), bg = bg, ink = ink, width = 46.dp, height = 68.dp, fontSize = 40.sp, index = index, split = split)
}

/**
 * Heat pump: a scale from 1 to 6 with the JAZ value as a marker (docs/heating-screens.md).
 * The bar fills and the marker slides to the value; it does not wrap like the old ring.
 */
@Composable
fun JazScale(jaz: Double?, on: Color, hero: Color, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val fraction = (((jaz ?: 1.0) - 1.0) / 5.0).coerceIn(0.0, 1.0).toFloat()
    val pos = remember { Animatable(if (reduced) fraction else 0f) }
    LaunchedEffect(fraction) {
        pos.animateTo(fraction, tween(durationMillis = motionMs(reduced, 1100), easing = AppEase))
    }
    Canvas(modifier) {
        val h = 22.dp.toPx()
        val r = h / 2
        val top = size.height / 2 - r
        val travel = size.width - 2 * r
        val cx = r + travel * pos.value
        drawRoundRect(on.copy(alpha = 0.25f), Offset(0f, top), Size(size.width, h), CornerRadius(r))
        drawRoundRect(on, Offset(0f, top), Size(cx + r, h), CornerRadius(r))
        drawCircle(hero, radius = 11.dp.toPx(), center = Offset(cx, size.height / 2))
        drawCircle(on, radius = 11.dp.toPx(), center = Offset(cx, size.height / 2), style = Stroke(width = 3.dp.toPx()))
    }
}

/** A pellet silo: the fill rises to [fraction] of its capacity, with pellets as small dots. */
@Composable
fun Silo(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val level = remember { Animatable(if (reduced) fraction else 0f) }
    LaunchedEffect(fraction) {
        level.animateTo(fraction.coerceIn(0f, 1f), tween(durationMillis = motionMs(reduced, 1000), easing = AppEase))
    }
    Canvas(modifier) {
        val stroke = 4.dp.toPx()
        val bodyH = size.height * 0.80f
        val left = stroke / 2
        val right = size.width - stroke / 2
        val top = stroke / 2
        val bottomBody = bodyH
        val outline = Path().apply {
            moveTo(left, top + 14.dp.toPx())
            quadraticTo(size.width / 2, top - 6.dp.toPx(), right, top + 14.dp.toPx())
            lineTo(right, bottomBody)
            lineTo(size.width / 2 + size.width * 0.16f, size.height - stroke / 2)
            lineTo(size.width / 2 - size.width * 0.16f, size.height - stroke / 2)
            lineTo(left, bottomBody)
            close()
        }
        val filledTop = bottomBody - (bottomBody - top) * level.value
        drawContext.canvas.save()
        drawContext.canvas.clipPath(outline)
        run {
            drawRect(
                color.copy(alpha = 0.9f),
                topLeft = Offset(0f, filledTop),
                size = Size(size.width, size.height - filledTop),
            )
            var y = filledTop + 10.dp.toPx()
            var row = 0
            while (y < size.height) {
                val offset = if (row % 2 == 0) 0f else 9.dp.toPx()
                var x = 8.dp.toPx() + offset
                while (x < size.width) {
                    drawCircle(Color.White.copy(alpha = 0.28f), radius = 2.4.dp.toPx(), center = Offset(x, y))
                    x += 18.dp.toPx()
                }
                y += 11.dp.toPx()
                row++
            }
        }
        drawContext.canvas.restore()
        drawPath(outline, color, style = Stroke(stroke))
    }
}

/** Radiator fins: one bar per billing period, heights relative to the largest period. */
@Composable
fun Fins(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEachIndexed { i, v ->
            val target = v.coerceIn(0.04f, 1f)
            val rise = remember { Animatable(if (reduced) target else 0.04f) }
            LaunchedEffect(target) {
                rise.animateTo(
                    target,
                    tween(durationMillis = motionMs(reduced, 800), delayMillis = if (reduced) 0 else 150 + i * 80, easing = AppEase),
                )
            }
            val h = rise.value
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(h)
                    .clip(RoundedCornerShape(6.dp))
                    .background(color),
            )
        }
    }
}

// ---------- frame and shared forms ----------

@Composable
private fun HeatFrame(
    type: HeatingType,
    dark: Boolean,
    subtitle: String?,
    visual: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        HeroBand(
            section = Section.OIL,
            dark = dark,
            title = type.label,
            subtitle = subtitle,
            colors = heatingPalette(type, dark),
        ) { visual() }
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = body,
        )
    }
}

@Composable
private fun SaveGate(model: AppModel, dark: Boolean) {
    if (model.canSaveHeating) return
    Plate(dark = dark, title = "Пока только просмотр") {
        Text(
            "Записи этого источника сохранятся вместе с обновлённой веб-версией. " +
                "Попробовать можно в демо-аккаунте.",
            color = if (dark) C.dPlateMute else C.plateMute,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
    }
}

/** Date chips (Сегодня / Вчера) plus the date field, as on the meter screens. */
@Composable
private fun HeatDate(date: String, dark: Boolean, accent: Color, onAccent: Color, onChange: (String) -> Unit) {
    val today = Dates.today()
    val yesterday = isoDaysAgo(1)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectChip("Сегодня", date == today, accent, onAccent, dark) { onChange(today) }
        SelectChip("Вчера", date == yesterday, accent, onAccent, dark) { onChange(yesterday) }
    }
    Spacer(Modifier.height(12.dp))
    FormField(
        label = "Дата", value = date, onValueChange = onChange, dark = dark,
        placeholder = "ГГГГ-ММ-ДД", modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ErrorLine(text: String?, dark: Boolean) {
    if (text == null) return
    Spacer(Modifier.height(8.dp))
    Text(text, color = if (dark) C.dBad else C.bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

/** One reading: the big number, the date, and a button. [submit] returns an error message or null. */
@Composable
private fun ReadingPlate(
    title: String,
    unit: String,
    placeholder: String?,
    model: AppModel,
    dark: Boolean,
    colors: SectionPalette,
    submit: (date: String, value: Double) -> String?,
) {
    var value by rememberSaveable(title) { mutableStateOf("") }
    var date by rememberSaveable(title) { mutableStateOf(Dates.today()) }
    var error by remember { mutableStateOf<String?>(null) }
    Plate(dark = dark, title = title) {
        BigNumberField(value = value, onValueChange = { value = it; error = null }, unit = unit, dark = dark, placeholder = placeholder)
        Spacer(Modifier.height(14.dp))
        HeatDate(date, dark, colors.hero, colors.on) { date = it; error = null }
        ErrorLine(error, dark)
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            text = "Записать",
            dark = dark,
            enabled = model.canSaveHeating && value.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val v = parseNum(value)
            if (v == null) {
                error = "Введите число."
            } else {
                error = submit(date.trim(), v)
                if (error == null) value = ""
            }
        }
    }
}

/** Tariff and facts of a meter-type source. */
@Composable
private fun TariffPlate(src: HeatingSource, model: AppModel, dark: Boolean, showKwh: Boolean, showNorm: Boolean) {
    val c = meterCalc(src.asMeter())
    val type = HeatingType.byId(src.id) ?: HeatingType.OTHER
    var since by rememberSaveable(src.id) { mutableStateOf(Dates.today()) }
    var fix by rememberSaveable(src.id) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var price by rememberSaveable(src.id) { mutableStateOf(trimHeat(c.price)) }
    var base by rememberSaveable(src.id) { mutableStateOf(trimHeat(c.base)) }
    var abs by rememberSaveable(src.id) { mutableStateOf(trimHeat(c.abs)) }
    var norm by rememberSaveable(src.id) { mutableStateOf(trimHeat(src.norm)) }
    var kwh by rememberSaveable(src.id) { mutableStateOf(trimHeat(src.kwhPerUnit)) }
    var capacity by rememberSaveable(src.id) { mutableStateOf(trimHeat(src.capacity)) }
    Plate(dark = dark, title = "Тариф") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(
                label = "Цена за ${src.unit}, €", value = price, onValueChange = { price = it }, dark = dark,
                decimal = true, modifier = Modifier.weight(1f),
            )
            FormField(
                label = "Grundpreis, € в год", value = base, onValueChange = { base = it }, dark = dark,
                decimal = true, modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(
                label = "Abschlag, € в месяц", value = abs, onValueChange = { abs = it }, dark = dark,
                decimal = true, modifier = Modifier.weight(1f),
            )
            if (showNorm) {
                FormField(
                    label = "Норма, ${src.unit} в год", value = norm, onValueChange = { norm = it }, dark = dark,
                    decimal = true, modifier = Modifier.weight(1f),
                )
            }
        }
        if (showKwh) {
            Spacer(Modifier.height(12.dp))
            FormField(
                label = "кВт·ч в одной единице (${src.unit})", value = kwh, onValueChange = { kwh = it }, dark = dark,
                decimal = true, hint = "Газ: ~10,5 кВт·ч на м³. Точное число — в счёте (Brennwert × Zustandszahl).",
            )
        }
        Spacer(Modifier.height(12.dp))
        TariffSinceFields(since, { since = it }, fix, { fix = it }, error, dark)
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Сохранить тариф", dark, enabled = model.canSaveHeating, modifier = Modifier.fillMaxWidth()) {
            error = model.saveHeatingSettings(
                type = type,
                price = parseNum(price) ?: c.price,
                base = parseNum(base) ?: c.base,
                abs = parseNum(abs) ?: c.abs,
                norm = parseNum(norm) ?: src.norm,
                kwhPerUnit = parseNum(kwh) ?: src.kwhPerUnit,
                capacity = parseNum(capacity) ?: src.capacity,
                since = since.trim(),
                fix = fix,
            )
        }
        TariffHistory(src.tariffs, src.abschlags, "€", dark) { date, isAbs -> model.deleteHeatingHistory(type, date, isAbs) }
    }
}

private fun trimHeat(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

// ---------- screens ----------

/** Gas, district heating and "other": meter readings, each with its own visual. */
@Composable
fun MeterSourceScreen(type: HeatingType, model: AppModel, dark: Boolean) {
    val src = model.heatingSource(type) ?: defaultHeatingSource(type)
    val colors = heatingPalette(type, dark)
    val c = meterCalc(src.asMeter())
    val monthQty = c.months.lastOrNull()?.let { it.fcQty ?: it.qty } ?: 0.0
    val monthKwh = energyKwh(monthQty, src.kwhPerUnit)
    val plateInk = if (dark) C.dPlateInk else C.plateInk
    val mute = if (dark) C.dPlateMute else C.plateMute

    HeatFrame(
        type = type,
        dark = dark,
        subtitle = if (c.price > 0) "${fmt(c.price, 2)} € за ${src.unit}" else "тариф пока не задан",
        visual = {
            when (type) {
                HeatingType.GAS -> Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GasDrum(value = c.r.lastOrNull()?.value ?: 0.0, colors = colors, unit = src.unit)
                    Spacer(Modifier.height(12.dp))
                    AnimatedNumber(value = monthQty, format = { fmt(it, 1) }) {
                        Text("$it ${src.unit} за месяц", color = colors.on, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                HeatingType.DISTRICT -> Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    AnimatedNumber(value = monthKwh, format = { "${fmt(it)} кВт·ч" }) {
                        Text(it, color = colors.on, fontFamily = Unbounded, fontSize = 34.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(16.dp))
                    PipeFlow(color = colors.on, modifier = Modifier.fillMaxWidth().height(64.dp), pulseOn = c.r.lastOrNull()?.value ?: 0.0)
                }
                else -> {
                    Odometer(value = c.r.lastOrNull()?.value ?: 0.0, unit = src.unit)
                }
            }
        },
    ) {
        SaveGate(model, dark)
        ReadingPlate(
            title = "Новое показание",
            unit = src.unit,
            placeholder = c.r.lastOrNull()?.let { fmt(it.value, 1).replace(" ", "") },
            model = model,
            dark = dark,
            colors = colors,
        ) { date, v ->
            val before = c.r.lastOrNull { Dates.parseUtc(it.date) < Dates.parseUtc(date) }
            if (before != null && v < before.value) {
                "Меньше прошлого показания (${fmt(before.value, 1)}). Проверьте число."
            } else {
                model.addHeatingReading(type, date, v)
            }
        }
        TariffPlate(src, model, dark, showKwh = type == HeatingType.GAS, showNorm = type != HeatingType.DISTRICT)
        Plate(dark = dark, title = "Итоги") {
            TpRow(
                label = "В день",
                value = "${fmt(c.daily ?: 0.0, 1)} ${src.unit}",
                sub = "${fmt(energyKwh(c.daily ?: 0.0, src.kwhPerUnit), 1)} кВт·ч",
                dark = dark,
            )
            TpRow(
                label = "Год выйдет в",
                value = eur(c.yearCost ?: 0.0),
                sub = "${fmt(c.year ?: 0.0, 1)} ${src.unit} за год",
                dark = dark,
            )
        }
        if (c.months.isNotEmpty()) {
            Plate(dark = dark, title = "По месяцам, ${src.unit}") {
                BarChart(
                    labels = c.months.map { shortMonth(it.key) + if (it.fc) "*" else "" },
                    series = listOf(
                        ChartSeries(
                            label = src.unit,
                            values = c.months.map { it.fcQty ?: it.qty },
                            color = colors.bar,
                            forecast = c.months.map { it.fc },
                        ),
                    ),
                    line = null,
                    stacked = false,
                    ink = plateInk,
                    barColor = colors.bar,
                )
                Spacer(Modifier.height(12.dp))
                DataTable(
                    headers = listOf("Месяц", src.unit, "€"),
                    rows = c.months.reversed().map { m ->
                        listOf(
                            TableCell.Text(m.label + if (m.fc) " *" else ""),
                            TableCell.Text(fmt(m.fcQty ?: m.qty, 1)),
                            TableCell.Text(fmt(m.cost ?: 0.0, 2)),
                        )
                    },
                    dark = dark,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Звёздочка — прогноз по последнему темпу. Между показаниями расход распределён по дням.",
                    color = mute, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
        }
    }
}

/** Heat pump: JAZ ring, electricity readings, optional heat-meter readings. */
@Composable
fun HeatPumpScreen(model: AppModel, dark: Boolean) {
    val type = HeatingType.HEAT_PUMP
    val src = model.heatingSource(type) ?: defaultHeatingSource(type)
    val colors = heatingPalette(type, dark)
    val result = jaz(src.readings, src.heat)
    val c = meterCalc(src.asMeter())
    val mute = if (dark) C.dPlateMute else C.plateMute

    HeatFrame(
        type = type,
        dark = dark,
        subtitle = "электричество → тепло",
        visual = {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val jazValue = result.jaz
                if (jazValue != null) {
                    AnimatedNumber(value = jazValue, format = { fmt(it, 1) }) {
                        Text(it, color = colors.on, fontFamily = Unbounded, fontSize = 46.sp, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Text("—", color = colors.on, fontFamily = Unbounded, fontSize = 46.sp, fontWeight = FontWeight.Medium)
                }
                Text("JAZ", color = colors.on, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(14.dp))
                JazScale(jaz = jazValue, on = colors.on, hero = colors.hero, modifier = Modifier.fillMaxWidth().height(40.dp))
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("1", color = colors.on, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("6", color = colors.on, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("Воздух 3–4 · Земля 4–5", color = colors.on, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        },
    ) {
        SaveGate(model, dark)
        HeatPumpReadingPlate(model, dark, colors, src)
        TariffPlate(src, model, dark, showKwh = false, showNorm = false)
        Plate(dark = dark, title = "Итоги") {
            if (result.jaz != null) {
                TpRow(
                    label = "Эффективность",
                    value = fmt(result.jaz ?: 0.0, 1),
                    sub = "${fmt(result.heatKwh ?: 0.0)} кВт·ч тепла за ${fmt(result.elecKwh ?: 0.0)} кВт·ч электричества",
                    dark = dark,
                )
            } else {
                Text(
                    "Чтобы увидеть КПД, добавьте показания теплосчётчика: тепло и электричество за одни и те же даты.",
                    color = mute, fontSize = 14.sp, lineHeight = 20.sp,
                )
            }
            TpRow(
                label = "Электричество в день",
                value = "${fmt(c.daily ?: 0.0, 1)} кВт·ч",
                sub = "${fmt(c.yearCost ?: 0.0)} € за год при нынешнем тарифе",
                dark = dark,
            )
        }
    }
}

@Composable
private fun HeatPumpReadingPlate(model: AppModel, dark: Boolean, colors: SectionPalette, src: HeatingSource) {
    var elec by rememberSaveable { mutableStateOf("") }
    var heat by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(Dates.today()) }
    var error by remember { mutableStateOf<String?>(null) }
    Plate(dark = dark, title = "Новые показания") {
        BigNumberField(
            value = elec,
            onValueChange = { elec = it; error = null },
            unit = "кВт·ч",
            dark = dark,
            placeholder = src.readings.lastOrNull()?.let { fmt(it.value).replace(" ", "") },
        )
        Spacer(Modifier.height(12.dp))
        FormField(
            label = "Теплосчётчик, кВт·ч (необязательно)", value = heat, onValueChange = { heat = it; error = null },
            dark = dark, decimal = true,
            hint = "Тепло, которое дал тепловой насос. Без него КПД не считается.",
        )
        Spacer(Modifier.height(14.dp))
        HeatDate(date, dark, colors.hero, colors.on) { date = it; error = null }
        ErrorLine(error, dark)
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            "Записать",
            dark,
            enabled = model.canSaveHeating && elec.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val e = parseNum(elec)
            val h = parseNum(heat)
            val before = src.readings.lastOrNull { Dates.parseUtc(it.date) < Dates.parseUtc(date.trim()) }
            error = when {
                e == null -> "Введите показание электросчётчика."
                before != null && e < before.value -> "Меньше прошлого показания (${fmt(before.value)}). Проверьте число."
                else -> model.addHeatingReading(HeatingType.HEAT_PUMP, date.trim(), e)
                    ?: if (h != null) model.addHeatingReading(HeatingType.HEAT_PUMP, date.trim(), h, heat = true) else null
            }
            if (error == null) {
                elec = ""
                heat = ""
            }
        }
    }
}

/** Pellets: deliveries, optional stock checks, the silo. */
@Composable
fun PelletsScreen(model: AppModel, dark: Boolean) {
    val type = HeatingType.PELLETS
    val src = model.heatingSource(type) ?: defaultHeatingSource(type)
    val colors = heatingPalette(type, dark)
    val dc = deliveryCalc(src.deliveries, src.checks)
    val mute = if (dark) C.dPlateMute else C.plateMute
    val fill = if (src.capacity > 0) ((dc.remainingKg ?: 0.0) / src.capacity).toFloat() else 0f

    HeatFrame(
        type = type,
        dark = dark,
        subtitle = if (src.capacity > 0) "склад ${fmt(src.capacity)} кг" else "укажите объём склада ниже",
        visual = {
            Row(Modifier.fillMaxWidth().height(220.dp), verticalAlignment = Alignment.CenterVertically) {
                Silo(fraction = fill, color = colors.on, modifier = Modifier.width(150.dp).height(200.dp))
                Spacer(Modifier.width(20.dp))
                Column {
                    val remaining = dc.remainingKg
                    if (remaining != null) {
                        AnimatedNumber(value = remaining, format = { fmt(it) }) {
                            Text(it, color = colors.on, fontFamily = Unbounded, fontSize = 32.sp, fontWeight = FontWeight.Medium)
                        }
                        Text("кг на складе", color = colors.on, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("—", color = colors.on, fontFamily = Unbounded, fontSize = 32.sp)
                        Text("нет замера склада", color = colors.on, fontSize = 13.sp)
                    }
                    val days = dc.daysLeft
                    if (days != null) {
                        Spacer(Modifier.height(14.dp))
                        AnimatedNumber(value = days, format = { fmt(it) }) {
                            Text(it, color = colors.on, fontFamily = Unbounded, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                        }
                        Text("${pluralDays(days.toInt())} хватит", color = colors.on, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) {
        SaveGate(model, dark)
        DeliveryPlate(model, dark, colors, src)
        StockPlate(model, dark, colors, src)
        TariffPlate(src, model, dark, showKwh = false, showNorm = false)
        Plate(dark = dark, title = "Итоги") {
            TpRow(
                label = "Сгорает в день",
                value = "${fmt(dc.dailyKg ?: 0.0, 1)} кг",
                sub = if (dc.usesChecks) "по замерам склада" else "между поставками",
                dark = dark,
            )
            TpRow(
                label = "Цена за кг",
                value = "${fmt(dc.eurPerKg ?: 0.0, 3)} €",
                sub = "${fmt(dc.cost ?: 0.0, 2)} € за период",
                dark = dark,
            )
        }
        if (src.deliveries.isNotEmpty()) {
            Plate(dark = dark, title = "Поставки") {
                DataTable(
                    headers = listOf("Дата", "кг", "€"),
                    rows = src.deliveries.sortedByDescending { Dates.parseUtc(it.d) }.map { d ->
                        listOf(TableCell.Text(shortDate(d.d)), TableCell.Text(fmt(d.kg)), TableCell.Text(fmt(d.eur, 2)))
                    },
                    dark = dark,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Без замеров склада расход считается между поставками: сгорело столько, сколько привезли в прошлый раз.",
                    color = mute, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun DeliveryPlate(model: AppModel, dark: Boolean, colors: SectionPalette, src: HeatingSource) {
    var kg by rememberSaveable { mutableStateOf("") }
    var eur by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(Dates.today()) }
    var error by remember { mutableStateOf<String?>(null) }
    Plate(dark = dark, title = "Поставка") {
        BigNumberField(value = kg, onValueChange = { kg = it; error = null }, unit = "кг", dark = dark)
        Spacer(Modifier.height(12.dp))
        FormField(label = "Сумма, €", value = eur, onValueChange = { eur = it }, dark = dark, decimal = true)
        Spacer(Modifier.height(14.dp))
        HeatDate(date, dark, colors.hero, colors.on) { date = it; error = null }
        ErrorLine(error, dark)
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Записать поставку", dark, enabled = model.canSaveHeating && kg.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            val k = parseNum(kg)
            error = if (k == null || k <= 0) "Сколько килограммов привезли?" else model.addHeatingDelivery(HeatingType.PELLETS, date.trim(), k, parseNum(eur) ?: 0.0)
            if (error == null) {
                kg = ""
                eur = ""
            }
        }
    }
}

@Composable
private fun StockPlate(model: AppModel, dark: Boolean, colors: SectionPalette, src: HeatingSource) {
    var kg by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(Dates.today()) }
    var error by remember { mutableStateOf<String?>(null) }
    Plate(dark = dark, title = "Замер склада") {
        BigNumberField(
            value = kg, onValueChange = { kg = it; error = null }, unit = "кг", dark = dark,
            placeholder = src.checks.lastOrNull()?.let { fmt(it.kg) },
        )
        Spacer(Modifier.height(14.dp))
        HeatDate(date, dark, colors.hero, colors.on) { date = it; error = null }
        ErrorLine(error, dark)
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Записать замер", dark, enabled = model.canSaveHeating && kg.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            val k = parseNum(kg)
            error = if (k == null || k < 0) "Сколько кг осталось на складе?" else model.addHeatingStockCheck(HeatingType.PELLETS, date.trim(), k)
            if (error == null) kg = ""
        }
    }
}

/** Radiator allocators: units per reading, the yearly statement sets the price per unit. */
@Composable
fun AllocatorsScreen(model: AppModel, dark: Boolean) {
    val type = HeatingType.ALLOCATORS
    val src = model.heatingSource(type) ?: defaultHeatingSource(type)
    val colors = heatingPalette(type, dark)
    val uc = unitsCalc(src.readings, src.statements)
    val mute = if (dark) C.dPlateMute else C.plateMute
    val perDay = uc.periods.map { (it.units / it.days).toFloat() }.takeLast(10)
    val peak = perDay.maxOrNull()?.takeIf { it > 0f } ?: 1f
    val fins = perDay.map { it / peak }

    HeatFrame(
        type = type,
        dark = dark,
        subtitle = uc.unitPrice?.let { "${fmt(it, 2)} € за единицу" } ?: "цена за единицу — после выписки",
        visual = {
            Column(Modifier.fillMaxWidth()) {
                Fins(values = fins, color = colors.on, modifier = Modifier.fillMaxWidth().height(170.dp))
                Spacer(Modifier.height(14.dp))
                val used = uc.usedUnits
                if (used != null) {
                    AnimatedNumber(value = used, format = { fmt(it) }) {
                        Text(it, color = colors.on, fontFamily = Unbounded, fontSize = 30.sp, fontWeight = FontWeight.Medium)
                    }
                    Text("единиц за период", color = colors.on, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) {
        SaveGate(model, dark)
        ReadingPlate(
            title = "Показания на радиаторах",
            unit = "ед.",
            placeholder = src.readings.lastOrNull()?.let { fmt(it.value) },
            model = model,
            dark = dark,
            colors = colors,
        ) { date, v ->
            val before = src.readings.lastOrNull { Dates.parseUtc(it.date) < Dates.parseUtc(date) }
            if (before != null && v < before.value) {
                "Меньше прошлого показания (${fmt(before.value)}). Проверьте число."
            } else {
                model.addHeatingReading(type, date, v)
            }
        }
        StatementPlate(model, dark, colors)
        Plate(dark = dark, title = "Итоги") {
            TpRow(
                label = "Цена за единицу",
                value = uc.unitPrice?.let { "${fmt(it, 2)} €" } ?: "—",
                sub = "из последней выписки: евро ÷ единицы",
                dark = dark,
            )
            TpRow(
                label = "В день",
                value = "${fmt(uc.perDay ?: 0.0, 2)} ед.",
                sub = uc.cost?.let { "${eur(it, 2)} за период" } ?: "без выписки — только единицы",
                dark = dark,
            )
            TpRow(
                label = "Год выйдет в",
                value = uc.yearEur?.let { eur(it) } ?: "—",
                sub = "примерно при нынешнем темпе",
                dark = dark,
            )
        }
        Text(
            "Единицы сами по себе не евро. Евро появляются, когда вы вносите годовую выписку по Heizkostenverteiler.",
            color = mute, fontSize = 13.sp, lineHeight = 18.sp,
        )
    }
}

@Composable
private fun StatementPlate(model: AppModel, dark: Boolean, colors: SectionPalette) {
    var units by rememberSaveable { mutableStateOf("") }
    var eur by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(Dates.today()) }
    var error by remember { mutableStateOf<String?>(null) }
    Plate(dark = dark, title = "Годовая выписка") {
        Text(
            "Всего единиц в доме и сумма за них из Abschlussrechnung.",
            color = if (dark) C.dPlateMute else C.plateMute, fontSize = 14.sp, lineHeight = 20.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(label = "Единиц", value = units, onValueChange = { units = it; error = null }, dark = dark, decimal = true, modifier = Modifier.weight(1f))
            FormField(label = "Сумма, €", value = eur, onValueChange = { eur = it; error = null }, dark = dark, decimal = true, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        HeatDate(date, dark, colors.hero, colors.on) { date = it; error = null }
        ErrorLine(error, dark)
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Сохранить выписку", dark, enabled = model.canSaveHeating && units.isNotBlank() && eur.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            val u = parseNum(units)
            val e = parseNum(eur)
            error = if (u == null || e == null || u <= 0) "Введите единицы и сумму." else model.addHeatingStatement(HeatingType.ALLOCATORS, date.trim(), u, e)
            if (error == null) {
                units = ""
                eur = ""
            }
        }
    }
}

// ---------- router ----------

/**
 * The Отопление tab. With one chosen type it shows that type's screen; with several, a row of
 * chips at the top switches between them (oil included).
 */
@Composable
fun HeatingRouter(model: AppModel, dark: Boolean) {
    val chosen = model.heatingTypes.orEmpty()
    if (chosen.isEmpty()) {
        HeatingPlaceholder(chosen, dark)
        return
    }
    val focus = model.heatingFocus?.takeIf { it in chosen } ?: chosen.first()
    Column(Modifier.fillMaxSize()) {
        if (chosen.size > 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chosen.forEach { t ->
                    val p = heatingPalette(t, dark)
                    SelectChip(t.label, selected = t == focus, fill = p.hero, onFill = p.on, dark = dark) {
                        model.heatingFocus = t
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (focus) {
                HeatingType.OIL -> OilScreen(model, dark)
                HeatingType.HEAT_PUMP -> HeatPumpScreen(model, dark)
                HeatingType.PELLETS -> PelletsScreen(model, dark)
                HeatingType.ALLOCATORS -> AllocatorsScreen(model, dark)
                else -> MeterSourceScreen(focus, model, dark)
            }
        }
    }
}
