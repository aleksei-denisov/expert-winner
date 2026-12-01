package app.homemeters.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AddReadingResult
import app.homemeters.android.AppModel
import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.daysG
import app.homemeters.shared.calc.meterCalc
import app.homemeters.shared.calc.ymLabel
import java.util.Calendar
import java.util.Locale

@Composable
fun MeterScreen(section: Section, model: AppModel, dark: Boolean) {
    val s = model.stateNow
    val meter = if (section == Section.POWER) s.meters.power else s.meters.water
    val c = meterCalc(meter)
    val palette = sectionPalette(section, dark)
    val ink = palette.on
    val plate = if (dark) C.dPlate else C.plate
    val plateInk = if (dark) C.dPlateInk else C.plateInk
    val mute = if (dark) C.dPlateMute else C.plateMute
    val bad = if (dark) C.dBad else C.bad
    val isWater = meter.unit == "м³"
    val dp = if (isWater) 2 else 0
    val rd = if (isWater) 3 else 1

    val last = c.r.lastOrNull()
    val prev = if (c.r.size >= 2) c.r[c.r.size - 2] else null

    var valueText by rememberSaveable(section.id) { mutableStateOf("") }
    var dateText by rememberSaveable(section.id) { mutableStateOf(Dates.today()) }
    var valueHint by remember { mutableStateOf(defaultReadingHint(meter, last)) }
    var warning by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    // force recomposition when data changes (commits are async)
    @Suppress("UNUSED_EXPRESSION") refresh

    val priceText = if (meter.priceUnit == "ct") {
        "${fmt(meter.price, 2)} ct за ${meter.unit}"
    } else {
        "${fmt(meter.price, 2)} € за ${meter.unit}"
    }
    val since = if (last == null) {
        ""
    } else if (prev != null) {
        val days = ((Dates.parseUtc(last.date) - Dates.parseUtc(prev.date)) / Dates.DAY_MS).toInt()
        "${longDate(last.date)}: +${fmt(last.value - prev.value, dp)} ${meter.unit} за $days ${daysG(days)}"
    } else {
        "Показание от ${longDate(last.date)}"
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        HeroBand(
            section = section,
            dark = dark,
            subtitle = priceText,
        ) {
            if (last != null) {
                Spacer(Modifier.height(16.dp))
                Odometer(last.value, meter.unit)
                Spacer(Modifier.height(8.dp))
                Text(since, color = ink, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            } else {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Показаний пока нет. Перепишите число со счётчика — это десять секунд.",
                    color = ink,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(16.dp))
            Plate(dark = dark, title = "Новое показание") {
                BigNumberField(
                    value = valueText,
                    onValueChange = {
                        valueText = it
                        warning = null
                        valueHint = readingHint(it, meter, last, c.daily, dateText)
                    },
                    unit = meter.unit,
                    dark = dark,
                    placeholder = last?.let { fmt(it.value, rd).replace(" ", "") },
                )
                Spacer(Modifier.height(8.dp))
                Text(valueHint, color = mute, fontSize = 14.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(14.dp))
                val today = Dates.today()
                val yesterday = isoDaysAgo(1)
                val pickDate: (String) -> Unit = { d ->
                    dateText = d
                    valueHint = readingHint(valueText, meter, last, c.daily, d)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip("Сегодня", dateText == today, palette.hero, palette.on, dark) { pickDate(today) }
                    SelectChip("Вчера", dateText == yesterday, palette.hero, palette.on, dark) { pickDate(yesterday) }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormField(
                        label = "Дата",
                        value = dateText,
                        onValueChange = {
                            dateText = it
                            valueHint = readingHint(valueText, meter, last, c.daily, it)
                        },
                        dark = dark,
                        placeholder = "ГГГГ-ММ-ДД",
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "Добавить",
                        dark = dark,
                        modifier = Modifier.weight(1f).height(56.dp),
                        onClick = {
                            val v = parseNum(valueText)
                            if (v == null) {
                                warning = "Введите число со счётчика."
                            } else {
                                when (val result = model.addReading(section, dateText.trim(), v, force = warning != null)) {
                                    is AddReadingResult.Ok -> {
                                        valueText = ""
                                        warning = null
                                        valueHint = defaultReadingHint(meter, last)
                                    }
                                    is AddReadingResult.Error -> warning = result.message
                                    is AddReadingResult.SpikeWarning -> warning = result.message
                                }
                            }
                            refresh++
                        },
                    )
                }
                if (warning != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(warning!!, color = bad, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Typenschild
            if (c.months.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent, RoundedCornerShape(8.dp))
                        .padding(4.dp),
                ) {
                    Plate(dark = dark, title = "Итоги") {
                        val year = c.year ?: 0.0
                        val norm = meter.norm
                        val pct = if (norm > 0) year / norm * 100 else null
                        TpRow(
                            label = "За год выйдет",
                            value = "${fmt(year, if (isWater) 1 else 0)} ${meter.unit}",
                            sub = if (pct != null) {
                                "${fmt(pct)}% от нормы ${fmt(norm)} — ${if (pct > 100) "выше нормы" else "в норме"}"
                            } else {
                                "норма не задана"
                            },
                            alert = pct != null && pct > 100,
                            dark = dark,
                        )
                        TpRow(
                            label = "В день",
                            value = "${fmt(c.daily ?: 0.0, rd)} ${meter.unit}",
                            sub = "за последний период ${fmt(c.lastRate ?: 0.0, rd)} ${meter.unit}",
                            dark = dark,
                        )
                        TpRow(
                            label = "Год обойдётся в",
                            value = eur(c.yearCost ?: 0.0),
                            sub = "примерно ${eur((c.yearCost ?: 0.0) / 12)} в месяц",
                            dark = dark,
                        )
                        if (meter.abs > 0) {
                            val bal = (c.paid ?: 0.0) - (c.costTotal ?: 0.0)
                            TpRow(
                                label = "Abschlag ${eur(meter.abs)} в месяц",
                                value = (if (bal >= 0) "+" else "−") + eur(kotlin.math.abs(bal)),
                                sub = if (bal >= 0) "переплата, вернут" else "недоплата, придётся доплатить",
                                alert = bal < 0,
                                dark = dark,
                            )
                        } else {
                            TpRow(
                                label = "С начала учёта",
                                value = eur(c.costTotal ?: 0.0),
                                sub = "${fmt(c.used ?: 0.0, if (isWater) 1 else 0)} ${meter.unit} за ${fmt(c.days ?: 0.0)} ${daysG((c.days ?: 0.0).toInt())}",
                                dark = dark,
                            )
                        }
                    }
                }
            } else {
                Text(
                    "Ещё одно показание — и здесь появятся расход, прогноз и стоимость.",
                    color = if (dark) C.dPlateInk else C.plateInk,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // months chart + table
            if (c.months.isNotEmpty()) {
                Plate(dark = dark, title = "По месяцам, ${meter.unit}") {
                    val full = c.months.filter { !it.partial || it.fc }
                    BarChart(
                        labels = full.map { m -> shortMonth(m.key) + if (m.fc) "*" else "" },
                        series = listOf(
                            ChartSeries(
                                label = "Расход",
                                values = full.map { it.fcQty ?: it.qty },
                                color = palette.bar,
                                forecast = full.map { it.fc },
                            ),
                        ),
                        line = null,
                        stacked = false,
                        ink = plateInk,
                        barColor = palette.bar,
                    )
                    Spacer(Modifier.height(12.dp))
                    DataTable(
                        headers = listOf("Месяц", meter.unit) + if (meter.norm > 0) listOf("Норма", "€") else listOf("€"),
                        rows = c.months.reversed().map { m ->
                            val q = m.fcQty ?: m.qty
                            val over = meter.norm > 0 && q > meter.norm
                            val baseRow = listOf(
                                TableCell.Text(m.label + if (m.fc) " *" else if (m.partial) " (часть)" else ""),
                                TableCell.Text(
                                    (if (over) "↑ " else "") + fmt(q, dp),
                                    color = if (over) bad else null,
                                ),
                            )
                            if (meter.norm > 0) {
                                baseRow + listOf(
                                    TableCell.Text(fmt(m.norm ?: 0.0, dp)),
                                    TableCell.Text(fmt(m.cost ?: 0.0, 2)),
                                )
                            } else {
                                baseRow + listOf(TableCell.Text(fmt(m.cost ?: 0.0, 2)))
                            }
                        },
                        dark = dark,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Между показаниями расход распределён равномерно по дням. Звёздочка — текущий месяц, прогноз по последнему темпу.",
                        color = mute, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                }
            }

            // readings table
            Plate(dark = dark, title = "Показания") {
                if (c.r.isEmpty()) {
                    Text("Пока пусто.", color = mute, fontSize = 15.sp)
                } else {
                    DataTable(
                        headers = listOf("Дата", "Показание", "${meter.unit} в день", ""),
                        rows = c.r.reversed().map { reading ->
                            val idx = c.r.indexOf(reading)
                            val rate = if (idx > 0) {
                                val days = (Dates.parseUtc(reading.date) - Dates.parseUtc(c.r[idx - 1].date)) / Dates.DAY_MS
                                (reading.value - c.r[idx - 1].value) / days
                            } else null
                            listOf(
                                TableCell.Text(shortDate(reading.date)),
                                TableCell.Text(fmt(reading.value, if (isWater) 3 else 0)),
                                TableCell.Text(if (rate == null) "—" else fmt(rate, rd)),
                                TableCell.Custom { ConfirmDelete(dark = dark) { model.deleteReading(section, reading.date) } },
                            )
                        },
                        dark = dark,
                    )
                }
            }

            // tariff editor
            TariffEditor(model, section, meter, dark)
        }
    }
}

@Composable
private fun TariffEditor(
    model: AppModel,
    section: Section,
    meter: app.homemeters.shared.model.Meter,
    dark: Boolean,
) {
    var open by rememberSaveable(section.id) { mutableStateOf(false) }
    var price by rememberSaveable(section.id) { mutableStateOf(meter.price.let { trimNum(it) }) }
    var base by rememberSaveable(section.id) { mutableStateOf(trimNum(meter.base)) }
    var norm by rememberSaveable(section.id) { mutableStateOf(trimNum(meter.norm)) }
    var abs by rememberSaveable(section.id) { mutableStateOf(trimNum(meter.abs)) }
    var nk by rememberSaveable(section.id) { mutableStateOf(meter.nk) }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Тариф",
                color = if (dark) C.dPlateInk else C.plateInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (open) "▲" else "▼",
                color = if (dark) C.dPlateInk else C.plateInk,
                fontSize = 14.sp,
            )
        }
        if (open) {
            Plate(dark = dark) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormField(
                        label = "Цена за ${meter.unit}, ${if (meter.priceUnit == "ct") "центов" else "€"}",
                        value = price, onValueChange = { price = it }, dark = dark, decimal = true,
                        modifier = Modifier.weight(1f),
                    )
                    FormField(
                        label = "Grundpreis, € в год",
                        value = base, onValueChange = { base = it }, dark = dark, decimal = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormField(
                        label = "Норма, ${meter.unit} в год",
                        value = norm, onValueChange = { norm = it }, dark = dark, decimal = true,
                        modifier = Modifier.weight(1f),
                    )
                    FormField(
                        label = "Abschlag, € в месяц",
                        value = abs, onValueChange = { abs = it }, dark = dark, decimal = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                LabeledCheckbox("Оплачивается через Nebenkosten арендодателю", nk, dark) { nk = it }
                Spacer(Modifier.height(8.dp))
                Text("0 в норме или Abschlag — не учитывать.", color = if (dark) C.dPlateMute else C.plateMute, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Сохранить тариф", dark) {
                    model.saveTariff(
                        section,
                        price = parseNum(price) ?: meter.price,
                        base = parseNum(base) ?: meter.base,
                        norm = parseNum(norm) ?: meter.norm,
                        abs = parseNum(abs) ?: meter.abs,
                        nk = nk,
                    )
                }
            }
        }
    }
}

@Composable
fun LabeledCheckbox(label: String, checked: Boolean, dark: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .height(22.dp)
                .background(if (checked) (if (dark) C.dPlateInk else C.plateInk) else Color.Transparent, RoundedCornerShape(4.dp))
                .clickable { onChange(!checked) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (checked) "✓" else "",
                color = if (dark) C.dPlate else C.plate,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Spacer(Modifier.height(0.dp))
        Text(
            label,
            color = if (dark) C.dPlateInk else C.plateInk,
            fontSize = 15.sp,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** Mechanical counter (web .odo). */
@Composable
fun Odometer(value: Double, unit: String) {
    val dec = if (unit == "м³") 3 else 0
    val text = String.format(Locale.US, "%.${dec}f", value.coerceAtLeast(0.0))
    val intPart = if (dec > 0) text.substringBefore('.') else text
    val fracPart = if (dec > 0) text.substringAfter('.') else ""
    val padded = intPart.padStart(if (dec > 0) 5 else 6, '0')

    Row(verticalAlignment = Alignment.Bottom) {
        Row(
            Modifier
                .background(Color.Black, RoundedCornerShape(8.dp))
                .padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            padded.forEach { d -> DigitCell(d.toString(), red = false) }
            fracPart.forEach { d -> DigitCell(d.toString(), red = true) }
        }
        Text(
            " " + unit,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DigitCell(d: String, red: Boolean) {
    Box(
        Modifier
            .height(52.dp)
            .background(if (red) Color(0xFFC1121F) else Color(0xFF1F2326), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Digits roll like a mechanical counter when the reading changes.
        val reduced = rememberReducedMotion()
        AnimatedContent(
            targetState = d,
            transitionSpec = {
                (
                    slideInVertically(tween(motionMs(reduced, 380), easing = AppEase)) { it } +
                        fadeIn(tween(motionMs(reduced, 380)))
                    ).togetherWith(
                    slideOutVertically(tween(motionMs(reduced, 380), easing = AppEase)) { -it } +
                        fadeOut(tween(motionMs(reduced, 260))),
                )
            },
            label = "odometerDigit",
        ) { digit ->
            Text(digit, color = Color.White, fontFamily = Unbounded, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Local calendar date "YYYY-MM-DD" `days` ago, same clock as [Dates.today]. */
fun isoDaysAgo(days: Int): String {
    val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -days) }
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH),
    )
}

private fun trimNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%s", v.toString())

private fun defaultReadingHint(meter: app.homemeters.shared.model.Meter, last: app.homemeters.shared.model.Reading?): String =
    if (last != null) {
        val dp = if (meter.unit == "м³") 3 else 0
        "Прошлое показание — ${fmt(last.value, dp)} ${meter.unit}, ${longDate(last.date)}."
    } else {
        "Перепишите все цифры со счётчика."
    }

private fun readingHint(
    text: String,
    meter: app.homemeters.shared.model.Meter,
    last: app.homemeters.shared.model.Reading?,
    daily: Double?,
    date: String,
): String {
    val dp = if (meter.unit == "м³") 3 else 0
    val v = parseNum(text) ?: return defaultReadingHint(meter, last)
    if (last == null) return "Перепишите все цифры со счётчика."
    val d = if (date.length == 10) date else Dates.today()
    val days = (((Dates.parseUtc(d) - Dates.parseUtc(last.date)) / Dates.DAY_MS).coerceAtLeast(1)).toInt()
    val delta = v - last.value
    return if (delta < 0) {
        "Это меньше прошлого показания (${fmt(last.value, dp)})."
    } else {
        val usually = if (daily != null && daily > 0) ", обычно ${fmt(daily, if (dp > 0) 3 else 1)}" else ""
        "+${fmt(delta, dp)} ${meter.unit} за $days ${daysG(days)} — ${fmt(delta / days, if (dp > 0) 3 else 1)} в день$usually"
    }
}

fun shortDate(date: String): String {
    val p = date.split('-')
    return if (p.size == 3) "${p[2]}.${p[1]}.${p[0].takeLast(2)}" else date
}

fun longDate(date: String): String {
    val mon = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )
    val p = date.split('-')
    return if (p.size == 3) "${p[2].toInt()} ${mon[p[1].toInt() - 1]} ${p[0]}" else date
}

fun shortMonth(k: Int): String {
    val mon = listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
    return mon[Math.floorMod(k, 12)] + " " + String.format("%02d", Math.floorDiv(k, 12) % 100)
}
