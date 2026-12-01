package app.homemeters.android.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel
import app.homemeters.shared.calc.Cat
import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.SERIES
import app.homemeters.shared.calc.SummaryMonth
import app.homemeters.shared.calc.summaryCalc

@Composable
fun SummaryScreen(model: AppModel, dark: Boolean) {
    val s = model.repo.state
    val nowK = Dates.nowK()
    val calc = summaryCalc(s, nowK)
    val palette = sectionPalette(Section.SUM, dark)
    val ink = palette.on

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
                .padding(top = 24.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), start = 20.dp, end = 20.dp, bottom = 24.dp),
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
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (calc.months.isNotEmpty() && calc.avgTotal > 0) {
                Spacer(Modifier.height(20.dp))
                House(
                    avg = calc.avg,
                    avgTotal = calc.avgTotal,
                    dark = dark,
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
            }
            val year = Dates.today().take(4)
            val yearSum = calc.months.filter { Math.floorDiv(it.key, 12).toString() == year }.sumOf { it.total }
            val cur = calc.months.firstOrNull { it.key == nowK }
            if (calc.months.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "В $year уже ${eur(yearSum)}. В ${monthNamePrep(nowK)} пока внесено ${eur(cur?.total ?: 0.0)}.",
                    color = ink,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                )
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
    // keep ink referenced
    @Suppress("UNUSED_EXPRESSION") ink
}

/** The house: colored floors whose heights are the usual monthly cost. */
@Composable
private fun House(avg: Map<Cat, Double>, avgTotal: Double, dark: Boolean, onFloor: (Cat) -> Unit) {
    val order = listOf(Cat.oil, Cat.water, Cat.power, Cat.nk, Cat.rent)
    val parts = order.filter { (avg[it] ?: 0.0) > 0 }
    if (parts.isEmpty()) return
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
    val tot = if (avgTotal > 0) avgTotal else 1.0
    val H = 300f
    val roofInk = if (dark) C.dPlateMute else Color(0xFF26282A)

    // Floors stack up from the foundation on first open. Skipped when the system
    // animations are turned off (reduced motion).
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val grow = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) grow.animateTo(1f, tween(durationMillis = 1100, easing = FastOutSlowInEasing))
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // roof with the total inside the triangle
        Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val path = Path().apply {
                    moveTo(size.width / 2, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, roofInk)
            }
            Text(
                eur(avgTotal),
                color = if (dark) Color(0xFF0E0F10) else Color.White,
                fontFamily = Unbounded,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        // floors: top floor first (oil -> rent)
        parts.forEachIndexed { idx, cat ->
            val height = maxOf(52.0, (avg[cat] ?: 0.0) / tot * H)
            // Bottom floor rises first; each floor above starts a little later.
            val fromBottom = parts.lastIndex - idx
            val rise = ((grow.value - fromBottom * 0.12f) / 0.6f).coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height((height * rise).dp)
                    .background(floorColors.getValue(cat))
                    .clickable { onFloor(cat) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                val onColor = if (cat == Cat.power) Color.Black else Color.White
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(labels.getValue(cat), color = onColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(eur(avg[cat] ?: 0.0), color = onColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(roofInk, RoundedCornerShape(2.dp)),
        )
    }
}

private fun monthNamePrep(k: Int): String {    val names = listOf(
        "январе", "феврале", "марте", "апреле", "мае", "июне",
        "июле", "августе", "сентябре", "октябре", "ноябре", "декабре",
    )
    return names[Math.floorMod(k, 12)]
}

private fun shortLabel(k: Int): String {
    val mon = listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
    return mon[Math.floorMod(k, 12)] + " " + String.format("%02d", Math.floorDiv(k, 12) % 100)
}
