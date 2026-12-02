package app.homemeters.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel

private data class ModuleInfo(val id: String, val label: String, val desc: String, val color: Color, val onColor: Color)

private val MODULES = listOf(
    ModuleInfo("power", "Свет", "Показания счётчика электричества, расход, прогноз и стоимость.", C.power, Color.Black),
    ModuleInfo("water", "Вода", "Показания водосчётчика: расход и стоимость.", C.water, Color.White),
    ModuleInfo("heating", "Масло и отопление", "Уровень в баке, заправки, сколько хватит.", C.oil, Color.White),
    ModuleInfo("rent", "Аренда", "Платежи за жильё арендодателю.", C.rent, Color.White),
    ModuleInfo("nk", "Nebenkosten", "Доплаты арендодателю за коммунальные услуги.", C.nk, Color.White),
)

private val HOUSING = listOf(
    Triple("rent", "Снимаю жильё", "Аренда и Nebenkosten арендодателю."),
    Triple("own", "Своё жильё, без платежей", "Дом полностью ваш: учитываются только счётчики и расходы."),
    Triple("mortgage", "Своё жильё, плачу ипотеку", "Остаток и платежи по ипотеке (экран появится позже)."),
)

/**
 * First run («Добро пожаловать») and later «Что отслеживать» (opened from Настройки).
 * One screen, questions in order: housing expenses? -> housing type (only after «Да») -> modules.
 * Mirrors the web setup screen; the answers become `profile.housing` and `modules` in the account data.
 */
@Composable
fun SetupScreen(model: AppModel, dark: Boolean) {
    val first = model.needsSetup
    val reduced = rememberReducedMotion()
    val ink = if (dark) C.dPlateInk else C.plateInk
    val mute = if (dark) C.dPlateMute else C.plateMute
    val bad = if (dark) C.dBad else C.bad

    val start = remember { model.setupStart() }
    var exp by remember { mutableStateOf(start.exp) }          // "", "yes", "no"
    var housing by remember { mutableStateOf(start.housing) }  // "", "rent", "own", "mortgage"
    var mods by remember { mutableStateOf(start.modules) }
    var error by remember { mutableStateOf<String?>(null) }
    var errorTarget by remember { mutableStateOf("") }
    var errorTick by remember { mutableStateOf(0) }

    val rentOpen = (exp == "yes" && housing == "rent") || (!first && exp.isEmpty())

    fun pickExp(v: String) { exp = v; error = null }
    fun pickHousing(v: String) {
        housing = v
        // A first guess that can be changed: people who rent usually track rent and Nebenkosten.
        mods = if (v == "rent") mods + setOf("rent", "nk") else mods - setOf("rent", "nk")
        error = null
    }
    fun toggle(id: String) { mods = if (id in mods) mods - id else mods + id; error = null }

    fun save() {
        val visible = mods.filter { it != "rent" && it != "nk" || rentOpen }
        val fail = { text: String, target: String -> error = text; errorTarget = target; errorTick++ }
        when {
            first && exp.isEmpty() -> fail("Ответьте, нужно ли вести расходы на жильё.", "exp")
            exp == "yes" && housing.isEmpty() -> fail("Выберите тип жилья.", "housing")
            visible.isEmpty() -> fail("Выберите хотя бы один раздел.", "mods")
            else -> model.saveSetup(
                housing = if (exp == "no") "none" else if (exp == "yes") housing else "",
                modules = MODULES.map { it.id }.filter { it in visible },
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (dark) C.dPage else C.concrete)
            .verticalScroll(rememberScrollState())
            .padding(
                top = 40.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                start = 20.dp,
                end = 20.dp,
                bottom = 28.dp,
            ),
    ) {
        Text(
            if (first) "Добро пожаловать" else "Что отслеживать",
            color = ink,
            fontFamily = Unbounded,
            fontSize = 28.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            (if (first) "Отметьте, что вам нужно, — остальное не будет мешать. " else "") +
                "Это можно изменить позже в Настройках. Данные скрытых разделов не удаляются.",
            color = mute,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(20.dp))

        AttentionPlate(dark, "Вести учёт расходов на жильё?", flash = errorTarget == "exp", tick = errorTick) {
            ChoiceRow(false, exp == "yes", "Да", "Аренда, ипотека или своё жильё — вместе с общей стоимостью дома.", ink, mute, ink, dark) { pickExp("yes") }
            Divider(dark)
            ChoiceRow(false, exp == "no", "Нет, только счётчики", "Свет, вода или отопление — без расходов на жильё.", ink, mute, ink, dark) { pickExp("no") }
        }

        Fold(visible = exp == "yes", reduced = reduced) {
            Column {
                Spacer(Modifier.height(14.dp))
                AttentionPlate(dark, "Тип жилья", flash = errorTarget == "housing", tick = errorTick) {
                    HOUSING.forEachIndexed { i, (id, label, desc) ->
                        if (i > 0) Divider(dark)
                        ChoiceRow(false, housing == id, label, desc, ink, mute, ink, dark) { pickHousing(id) }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        AttentionPlate(dark, "Что отслеживать", flash = errorTarget == "mods", tick = errorTick) {
            MODULES.forEachIndexed { i, m ->
                val isRent = m.id == "rent" || m.id == "nk"
                val row = @Composable {
                    Column {
                        if (i > 0) Divider(dark)
                        ChoiceRow(true, m.id in mods, m.label, m.desc, ink, mute, m.color, dark, m.onColor) { toggle(m.id) }
                    }
                }
                if (isRent) Fold(visible = rentOpen, reduced = reduced) { row() } else row()
            }
        }

        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(tween(motionMs(reduced, 200), easing = AppEase)),
            exit = fadeOut(tween(motionMs(reduced, 120))),
        ) {
            Text(
                error ?: "",
                color = bad,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 14.dp),
            )
        }

        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = if (first) "Готово" else "Сохранить",
            dark = dark,
            modifier = Modifier.fillMaxWidth(),
        ) { save() }
        if (!first) {
            Spacer(Modifier.height(8.dp))
            GhostButton(text = "Отмена", dark = dark, onClick = { model.closeSetup() }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Opens when the answer needs a follow-up; closes faster than it opens. */
@Composable
private fun Fold(visible: Boolean, reduced: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(motionMs(reduced, 340), easing = AppEase)) +
            fadeIn(tween(motionMs(reduced, 280), easing = AppEase)),
        exit = shrinkVertically(tween(motionMs(reduced, 220), easing = AppEase)) +
            fadeOut(tween(motionMs(reduced, 140))),
    ) { content() }
}

@Composable
private fun Divider(dark: Boolean) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(if (dark) C.dPlateLine else C.plateLine))
}

/** A plate whose edge flashes red once when [flash] is set (a missing answer), restarted by [tick]. */
@Composable
private fun AttentionPlate(dark: Boolean, title: String, flash: Boolean, tick: Int, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    val glow = remember { Animatable(0f) }
    LaunchedEffect(tick) {
        if (flash && tick > 0) {
            glow.snapTo(1f)
            glow.animateTo(0f, tween(motionMs(reduced, 1100), delayMillis = if (reduced) 0 else 450, easing = AppEase))
        }
    }
    val bad = if (dark) C.dBad else C.bad
    Box(Modifier.border(3.dp, bad.copy(alpha = glow.value), RoundedCornerShape(8.dp))) {
        Plate(dark = dark, title = title, content = content)
    }
}

/** One radio (round) or checkbox (square) row. The checkbox takes the colour of its floor on «Дом». */
@Composable
private fun ChoiceRow(
    checkbox: Boolean,
    selected: Boolean,
    label: String,
    desc: String,
    ink: Color,
    mute: Color,
    accent: Color,
    dark: Boolean,
    onAccent: Color = Color.White,
    onClick: () -> Unit,
) {
    val reduced = rememberReducedMotion()
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.86f else 1f, tween(motionMs(reduced, 140)), label = "press")
    val fill by animateColorAsState(
        if (checkbox && selected) accent else Color.Transparent,
        tween(motionMs(reduced, 180)), label = "fill",
    )
    val mark by animateFloatAsState(if (selected) 1f else 0f, tween(motionMs(reduced, if (checkbox) 200 else 240), easing = AppEase), label = "mark")
    val boxLine = if (checkbox && selected) accent else ink
    val checkColor = onAccent

    Row(
        Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                interactionSource = src,
                indication = null,
                role = if (checkbox) Role.Checkbox else Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .padding(top = 2.dp)
                .size(24.dp)
                .scale(press)
                .clip(if (checkbox) RoundedCornerShape(6.dp) else CircleShape)
                .background(fill)
                .border(2.dp, boxLine, if (checkbox) RoundedCornerShape(6.dp) else CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checkbox) {
                Canvas(Modifier.size(24.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.25f, size.height * 0.52f)
                        lineTo(size.width * 0.43f, size.height * 0.70f)
                        lineTo(size.width * 0.76f, size.height * 0.32f)
                    }
                    // the tick is drawn in: the visible part of the path grows with [mark]
                    val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(p, false) }
                    val part = Path()
                    measure.getSegment(0f, measure.length * mark, part, true)
                    drawPath(part, checkColor, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            } else {
                Box(Modifier.size(12.dp).scale(mark).background(ink, CircleShape))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(desc, color = mute, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
