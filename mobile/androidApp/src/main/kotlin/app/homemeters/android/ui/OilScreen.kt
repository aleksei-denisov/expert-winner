package app.homemeters.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel
import app.homemeters.android.daysLeftHint
import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.daysG
import app.homemeters.shared.calc.oilCalc
import app.homemeters.shared.model.OilEntry

@Composable
fun OilScreen(model: AppModel, dark: Boolean) {
    val s = model.stateNow
    val oil = s.oil
    val c = oilCalc(oil)
    val nowL = c.nowL
    val nowD = c.nowD
    val ppl = c.ppl
    val daily = c.daily
    val recent = c.recent
    val daysLeft = c.daysLeft
    val days = c.days
    val palette = sectionPalette(Section.OIL, dark)
    val ink = palette.on
    val mute = if (dark) C.dPlateMute else C.plateMute
    val bad = if (dark) C.dBad else C.bad

    // measure form
    var mDate by rememberSaveable { mutableStateOf(Dates.today()) }
    var mCm by rememberSaveable { mutableStateOf("") }
    var mHint by rememberSaveable { mutableStateOf("Введите сантиметры — здесь появится объём в литрах.") }
    var mErr by remember { mutableStateOf<String?>(null) }

    // fill form
    var fDate by rememberSaveable { mutableStateOf(Dates.today()) }
    var fLiters by rememberSaveable { mutableStateOf("") }
    var fEur by rememberSaveable { mutableStateOf("") }
    var fErr by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    @Suppress("UNUSED_EXPRESSION") refresh

    val pct = if (nowL != null && oil.tankL > 0) (nowL / oil.tankL * 100).coerceIn(0.0, 100.0) else 0.0

    // The oil rises in the tank on entry and glides to a new level when a measurement is added.
    val reducedOil = rememberReducedMotion()
    val level = remember { Animatable(if (reducedOil) (pct / 100).toFloat() else 0f) }
    LaunchedEffect(pct) {
        level.animateTo((pct / 100).toFloat(), tween(durationMillis = motionMs(reducedOil, 1100), easing = AppEase))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        HeroBand(section = Section.OIL, dark = dark, subtitle = "бак ${fmt(oil.tankL)} л") {
            if (nowL != null) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    // tank gauge
                    Box(
                        Modifier
                            .width(84.dp)
                            .height(150.dp)
                            .background(Color.Transparent, RoundedCornerShape(16.dp))
                            .border(3.dp, ink, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(level.value)
                                .align(Alignment.BottomStart)
                                .background(ink),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AnimatedNumber(value = nowL, format = { "${fmt(it)} л" }) { liters ->
                            Text(liters, color = ink, fontSize = 30.sp, fontWeight = FontWeight.Medium)
                        }
                        Text("примерно, ${fmt(pct)}% бака", color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("замер ${longDate(nowD ?: "")}", color = ink, fontSize = 15.sp)
                        if (daysLeft != null) {
                            Text(
                                daysLeftHint(daysLeft) ?: "",
                                color = ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Замеров пока нет. Опустите щуп и запишите, на скольких сантиметрах масло.",
                    color = ink, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(16.dp))
            Plate(dark = dark, title = "Замер щупом") {
                BigNumberField(
                    value = mCm,
                    onValueChange = {
                        mCm = it
                        val v = parseNum(it)
                        mHint = if (v != null && oil.heightCm > 0) {
                            "Это примерно ${fmt(v / oil.heightCm * oil.tankL)} л."
                        } else {
                            "Введите сантиметры — здесь появится объём в литрах."
                        }
                    },
                    unit = "см",
                    dark = dark,
                )
                Spacer(Modifier.height(8.dp))
                Text(mHint, color = if (dark) C.dPlateMute else C.plateMute, fontSize = 14.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(12.dp))
                FormField(
                    label = "Дата замера", value = mDate, onValueChange = { mDate = it },
                    dark = dark, placeholder = "ГГГГ-ММ-ДД", modifier = Modifier.fillMaxWidth(),
                )
                if (mErr != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(mErr!!, color = bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Добавить замер", dark, modifier = Modifier.fillMaxWidth()) {
                    val cm = parseNum(mCm)
                    if (cm == null || mDate.isBlank()) {
                        mErr = "Введите сантиметры по щупу."
                    } else {
                        val msg = model.addOilMeasure(mDate.trim(), cm)
                        if (msg != null) mErr = msg else { mCm = ""; mErr = null }
                    }
                    refresh++
                }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Typenschild
            if (daily != null) {
                Plate(dark = dark, title = "Итоги") {
                    TpRow("Сейчас уходит", "${fmt(recent ?: 0.0, 1)} л/день", "по последним ~60 дням", dark = dark)
                    TpRow(
                        "В среднем",
                        "${fmt(daily, 1)} л/день",
                        "за ${fmt(days ?: 0.0)} ${daysG((days ?: 0.0).toInt())}",
                        dark = dark,
                    )
                    val full = c.months.filter { !it.partial && it.key < Dates.nowK() }
                    val avgM = if (ppl != null && full.isNotEmpty()) {
                        full.sumOf { it.qty * ppl } / full.size
                    } else null
                    TpRow(
                        "Отопление в месяц сейчас",
                        if (ppl != null) eur((recent ?: 0.0) * 30.4 * ppl) else "—",
                        if (ppl != null) {
                            "по текущему темпу и ${fmt(ppl, 2)} €/л" + (avgM?.let { "; в среднем за месяц ${eur(it)} — эта цифра на «Доме»" } ?: "")
                        } else "внесите заправку с ценой",
                        dark = dark,
                    )
                    TpRow(
                        "Закончится около",
                        if (daysLeft != null) {
                            shortDate(Dates.ymToDate(Dates.ym(System.currentTimeMillis() + (daysLeft * Dates.DAY_MS).toLong())))
                        } else "—",
                        "при нынешнем темпе",
                        alert = daysLeft != null && daysLeft < 45,
                        dark = dark,
                    )
                }
            } else {
                Text(
                    "Нужно минимум два замера, чтобы появился расход.",
                    color = if (dark) C.dPlateInk else C.plateInk,
                    fontSize = 16.sp, fontWeight = FontWeight.Medium,
                )
            }

            // fill form
            Plate(dark = dark, title = "Заправка") {
                BigNumberField(
                    value = fLiters,
                    onValueChange = { fLiters = it },
                    unit = "л",
                    dark = dark,
                )
                Spacer(Modifier.height(12.dp))
                FormField(
                    label = "Дата", value = fDate, onValueChange = { fDate = it },
                    dark = dark, placeholder = "ГГГГ-ММ-ДД", modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                FormField(label = "Сумма, €", value = fEur, onValueChange = { fEur = it }, dark = dark, decimal = true)
                if (fErr != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(fErr!!, color = bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Записать заправку", dark, modifier = Modifier.fillMaxWidth()) {
                    val l = parseNum(fLiters)
                    if (l == null) {
                        fErr = "Введите, сколько литров залили."
                    } else {
                        model.addOilFill(fDate.trim(), l, parseNum(fEur) ?: 0.0)
                        fLiters = ""; fEur = ""; fErr = null
                    }
                    refresh++
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "После заправки сделайте и замер щупом — расход посчитается точнее.",
                    color = mute, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }

            // months
            if (c.months.isNotEmpty()) {
                Plate(dark = dark, title = "По месяцам") {
                    val full = c.months.filter { !it.partial || it.fc }
                    BarChart(
                        labels = full.map { m -> shortMonth(m.key) + if (m.fc) "*" else "" },
                        series = listOf(
                            ChartSeries(
                                label = "Литры",
                                values = full.map { it.fcQty ?: it.qty },
                                color = palette.bar,
                                forecast = full.map { it.fc },
                            ),
                        ),
                        line = null,
                        stacked = false,
                        ink = if (dark) C.dPlateInk else C.plateInk,
                        barColor = palette.bar,
                    )
                    Spacer(Modifier.height(12.dp))
                    DataTable(
                        headers = listOf("Месяц", "Литры", "€, примерно"),
                        rows = c.months.reversed().map { m ->
                            val q = m.fcQty ?: m.qty
                            listOf(
                                TableCell.Text(m.label + if (m.fc) " *" else if (m.partial) " (часть)" else ""),
                                TableCell.Text(fmt(q)),
                                TableCell.Text(if (ppl != null) fmt(q * ppl, 2) else "—"),
                            )
                        },
                        dark = dark,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Щуп даёт приблизительные цифры — отдельные месяцы могут «скакать». Тренд за несколько месяцев надёжнее.",
                        color = mute, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                }
            }

            // records
            Plate(dark = dark, title = "Записи") {
                if (oil.entries.isEmpty()) {
                    Text("Пока пусто.", color = mute, fontSize = 15.sp)
                } else {
                    DataTable(
                        headers = listOf("Дата", "Что", "Литры", ""),
                        rows = c.entries.reversed().map { ref ->
                            val e = ref.entry
                            val cm = e.cm
                            val liters = e.l
                            val priceEur = e.eur
                            listOf(
                                TableCell.Text(shortDate(e.d)),
                                TableCell.Text(
                                    if (cm != null) "Замер, ${fmt(cm, 1)} см" else "Заправка" + (if ((priceEur ?: 0.0) > 0) ", ${eur(priceEur!!, 2)}" else ""),
                                ),
                                TableCell.Text(
                                    if (cm != null && oil.heightCm > 0) "≈ ${fmt(cm / oil.heightCm * oil.tankL)}"
                                    else "+" + fmt(liters ?: 0.0),
                                ),
                                TableCell.Custom { ConfirmDelete(dark = dark) { model.deleteOilEntry(e) } },
                            )
                        },
                        dark = dark,
                    )
                }
            }

            TankEditor(model, oil, dark)
        }
    }
}

@Composable
private fun TankEditor(model: AppModel, oil: app.homemeters.shared.model.Oil, dark: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    var tankL by rememberSaveable { mutableStateOf(trimNumStatic(oil.tankL)) }
    var heightCm by rememberSaveable { mutableStateOf(trimNumStatic(oil.heightCm)) }
    var nk by rememberSaveable { mutableStateOf(oil.nk) }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Бак",
                color = if (dark) C.dPlateInk else C.plateInk,
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            )
            Text(if (open) "▲" else "▼", color = if (dark) C.dPlateInk else C.plateInk, fontSize = 14.sp)
        }
        if (open) {
            Plate(dark = dark) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormField(
                        label = "Объём бака, л", value = tankL, onValueChange = { tankL = it },
                        dark = dark, decimal = true, modifier = Modifier.weight(1f),
                    )
                    FormField(
                        label = "Высота при полном баке, см", value = heightCm, onValueChange = { heightCm = it },
                        dark = dark, decimal = true, modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledCheckbox("Оплачивается через Nebenkosten арендодателю", nk, dark) { nk = it }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Сантиметры пересчитываются в литры линейно — верно для прямоугольных и батарейных баков.",
                    color = if (dark) C.dPlateMute else C.plateMute, fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Сохранить", dark) {
                    model.saveTank(
                        parseNum(tankL) ?: oil.tankL,
                        parseNum(heightCm) ?: oil.heightCm,
                        nk,
                    )
                }
            }
        }
    }
}

internal fun trimNumStatic(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
