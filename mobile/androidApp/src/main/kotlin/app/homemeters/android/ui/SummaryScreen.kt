package app.homemeters.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel
import app.homemeters.shared.calc.Cat
import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.SERIES
import app.homemeters.shared.calc.SummaryMonth
import app.homemeters.shared.calc.summaryCalc

/** Shown in place of real shares while there is no data: a plausible house, drawn in glass. */
private val PLACEHOLDER_SHARE = mapOf(
    Cat.oil to 0.7,
    Cat.water to 0.9,
    Cat.power to 1.1,
    Cat.nk to 0.8,
    Cat.rent to 1.5,
)

@Composable
fun SummaryScreen(model: AppModel, dark: Boolean) {
    val s = model.stateNow
    val nowK = Dates.nowK()
    val calc = summaryCalc(s, nowK) { model.moduleOn(it) }
    val palette = sectionPalette(Section.SUM, dark)
    val ink = palette.on
    val empty = calc.months.isEmpty() || calc.avgTotal <= 0

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        // hero band
        Column(
            Modifier
                .fillMaxWidth()
                .background(palette.hero)
                .padding(top = 24.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            val lead = if (calc.months.isEmpty()) {
                "Дом пока пустой. Начните со «Света» — внесите показание счётчика."
            } else if (calc.full.isEmpty()) {
                "Первый месяц ещё идёт"
            } else {
                "Столько стоит дом в обычный месяц"
            }
            Text(
                lead,
                color = ink,
                fontSize = 26.sp,
                lineHeight = 31.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(20.dp))
            House(
                model = model,
                avg = calc.avg,
                avgTotal = calc.avgTotal,
                dark = dark,
                empty = empty,
                revealKey = listOf(empty, calc.avgTotal, calc.avg),
                onFloor = { cat ->
                    model.selectSection(
                        when (cat) {
                            Cat.power -> Section.POWER
                            Cat.water -> Section.WATER
                            Cat.oil -> Section.OIL
                            Cat.rent -> Section.RENT
                            Cat.nk -> Section.NK
                        },
                    )
                },
            )
            if (empty) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Этажи станут цветными, когда появятся данные: показание, заправка или платёж.",
                    color = ink,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
            val year = Dates.today().take(4)
            val yearSum = calc.months.filter { Math.floorDiv(it.key, 12).toString() == year }.sumOf { it.total }
            val cur = calc.months.firstOrNull { it.key == nowK }
            if (calc.months.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                AnimatedNumber(value = yearSum, format = { eur(it) }) { yearText ->
                    Text(
                        "В $year уже $yearText. В ${monthNamePrep(nowK)} пока внесено ${eur(cur?.total ?: 0.0)}.",
                        color = ink,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Этаж — это статья, его высота — сколько она стоит в обычный месяц. Нажмите на этаж, чтобы открыть раздел.",
                    color = ink,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (calc.months.isNotEmpty()) {
                Plate(dark = dark, title = "По месяцам, €") {
                    val colors = mapOf(
                        Cat.rent to sectionPalette(Section.RENT, dark).bar,
                        Cat.nk to sectionPalette(Section.NK, dark).bar,
                        Cat.power to sectionPalette(Section.POWER, dark).bar,
                        Cat.water to sectionPalette(Section.WATER, dark).bar,
                        Cat.oil to sectionPalette(Section.OIL, dark).bar,
                    )
                    val seriesCats = SERIES.filter { c -> calc.months.any { (it[c] ?: 0.0) > 0 } }
                    BarChart(
                        labels = calc.months.map { m -> shortLabel(m.key) + if (m.key == nowK) " *" else "" },
                        series = seriesCats.map { c ->
                            ChartSeries(
                                label = when (c) {
                                    Cat.rent -> "Аренда"
                                    Cat.nk -> "Nebenkosten"
                                    Cat.power -> "Свет"
                                    Cat.water -> "Вода"
                                    Cat.oil -> "Масло"
                                },
                                values = calc.months.map { m -> m[c] ?: 0.0 },
                                color = colors.getValue(c),
                            )
                        },
                        line = null,
                        stacked = true,
                        ink = if (dark) C.dPlateInk else C.plateInk,
                        barColor = if (dark) C.dPlateInk else C.plateInk,
                    )
                    Spacer(Modifier.height(12.dp))
                    DataTable(
                        headers = listOf("Месяц", "Итого, €", "Из чего"),
                        rows = calc.months.reversed().map { m ->
                            listOf(
                                TableCell.Text(m.label + if (m.key == nowK) " *" else ""),
                                TableCell.Text(fmt(m.total), bold = true),
                                TableCell.Custom { MixBar(m, colors, ink, dark) },
                            )
                        },
                        dark = dark,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Звёздочка — текущий месяц: в нём только то, что уже внесено.",
                        color = if (dark) C.dPlateMute else C.plateMute,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { model.logout() }) {
                    Text("Выйти", color = if (dark) C.dPlateInk else C.plateInk, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MixBar(m: SummaryMonth, colors: Map<Cat, Color>, ink: Color, dark: Boolean) {
    val parts = SERIES.mapNotNull { c -> m[c]?.takeIf { it > 0 }?.let { it to colors.getValue(c) } }
    val total = parts.sumOf { it.first }
    Row(
        Modifier
            .height(10.dp)
            .width(120.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (dark) C.dPlateLine else C.plateLine),
    ) {
        if (total > 0) {
            parts.forEach { (v, c) ->
                Box(Modifier.weight(v.toFloat() / total.toFloat()).fillMaxSize().background(c))
            }
        }
    }
}

/**
 * The house: floors are the usual monthly cost, the roof carries the total.
 * With no data yet it is drawn with [PLACEHOLDER_SHARE] proportions and glass floors,
 * so the empty home still reads as a house waiting to be filled.
 */
@Composable
private fun House(
    model: AppModel,
    avg: Map<Cat, Double>,
    avgTotal: Double,
    dark: Boolean,
    empty: Boolean,
    revealKey: List<Any?>,
    onFloor: (Cat) -> Unit,
) {
    val order = listOf(Cat.oil, Cat.water, Cat.power, Cat.nk, Cat.rent)
    val shares = if (empty) PLACEHOLDER_SHARE else avg
    val parts = order.filter { (shares[it] ?: 0.0) > 0 }
    val tot = if (empty) PLACEHOLDER_SHARE.values.sum() else avgTotal.takeIf { it > 0 } ?: 1.0
    val floorColors = mapOf(
        Cat.oil to C.oil,
        Cat.water to C.water,
        Cat.power to C.power,
        Cat.nk to C.nk,
        Cat.rent to C.rent,
    )
    val labels = mapOf(
        Cat.oil to "Масло",
        Cat.water to "Вода",
        Cat.power to "Свет",
        Cat.nk to "Nebenkosten",
        Cat.rent to "Аренда",
    )
    val H = 360f
    val roofInk = if (dark) C.dPlateMute else Color(0xFF26282A)
    val glassInk = if (dark) C.dPlateInk else Color(0xFF26282A)

    // The house plays once per app session, and again only when the figures change
    // (a reading, a fill-up or a payment). Otherwise it is simply there.
    val reduced = rememberReducedMotion()
    val playNow = remember(revealKey) { !reduced && model.houseKey != revealKey }
    val grow = remember(revealKey) { Animatable(if (playNow) 0f else 1f) }
    LaunchedEffect(revealKey) {
        if (playNow) grow.animateTo(1f, androidx.compose.animation.core.tween(1200, easing = AppEase))
        model.houseKey = revealKey
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // roof: bold triangle, a chimney, the total inside
        Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                // chimney first, so the part inside the roof merges with it
                drawRect(
                    roofInk,
                    topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.70f, size.height * 0.16f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.09f, size.height * 0.42f),
                )
                val path = Path().apply {
                    moveTo(size.width / 2, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, roofInk)
            }
            if (empty) {
                Text(
                    "—",
                    color = if (dark) Color(0xFF0E0F10) else Color.White,
                    fontFamily = Unbounded,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 14.dp),
                )
            } else {
                AnimatedNumber(value = avgTotal, format = { eur(it) }, animate = playNow) { total ->
                    Text(
                        total,
                        color = if (dark) Color(0xFF0E0F10) else Color.White,
                        fontFamily = Unbounded,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            }
        }

        // floors, bottom-up rise; top floor first in the list
        parts.forEachIndexed { idx, cat ->
            val share = shares.getValue(cat)
            val height = maxOf(68.0, share / tot * H)
            // the bottom floor rises first; each floor above starts a little later
            val fromBottom = parts.lastIndex - idx
            val rise = ((grow.value - fromBottom * 0.12f) / 0.6f).coerceIn(0f, 1f)
            val floorModifier = Modifier
                .fillMaxWidth()
                .height((height * rise).dp)
            val surface = if (empty) {
                floorModifier
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.16f else 0.62f),
                                Color.White.copy(alpha = if (dark) 0.05f else 0.20f),
                            ),
                        ),
                    )
                    .border(1.5.dp, Color.White.copy(alpha = if (dark) 0.30f else 0.85f))
            } else {
                floorModifier.background(floorColors.getValue(cat))
            }
            Box(
                surface
                    .clickable(enabled = !empty) { onFloor(cat) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                val onColor = when {
                    empty -> glassInk
                    cat == Cat.power -> Color.Black
                    else -> Color.White
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        labels.getValue(cat),
                        color = onColor,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (empty) {
                        Text("—", color = onColor, fontFamily = Unbounded, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    } else {
                        AnimatedNumber(value = avg[cat] ?: 0.0, format = { eur(it) }, animate = playNow) { value ->
                            Text(
                                value,
                                color = onColor,
                                fontFamily = Unbounded,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // foundation: a heavy base slab
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(if (empty) Color.White.copy(alpha = if (dark) 0.2f else 0.7f) else roofInk, RoundedCornerShape(2.dp)),
        )
    }
}

private fun monthNamePrep(k: Int): String {
    val names = listOf(
        "январе", "феврале", "марте", "апреле", "мае", "июне",
        "июле", "августе", "сентябре", "октябре", "ноябре", "декабре",
    )
    return names[Math.floorMod(k, 12)]
}

private fun shortLabel(k: Int): String {
    val mon = listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
    return mon[Math.floorMod(k, 12)] + " " + String.format("%02d", Math.floorDiv(k, 12) % 100)
}
