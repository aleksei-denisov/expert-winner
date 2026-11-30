package app.homemeters.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel
import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.allPayments
import app.homemeters.shared.calc.ymLabel
import app.homemeters.shared.model.Payment

@Composable
fun PaymentsScreen(section: Section, model: AppModel, dark: Boolean) {
    val s = model.repo.state
    val acc = if (section == Section.NK) s.nk else s.rent
    val palette = sectionPalette(section, dark)
    val ink = palette.on
    val mute = if (dark) C.dPlateMute else C.plateMute
    val bad = if (dark) C.dBad else C.bad
    val isRent = section == Section.RENT

    val nowK = Dates.nowK()
    val payments = allPayments(acc, nowK)
    val curPaid = payments.any { Dates.ym(Dates.parseUtc(it.d)) == nowK }

    var pDate by rememberSaveable(section.id) { mutableStateOf(Dates.today()) }
    var pEur by rememberSaveable(section.id) { mutableStateOf(if (curPaid) "" else trimNumStatic(acc.monthly)) }
    var pNote by rememberSaveable(section.id) { mutableStateOf("") }
    var pErr by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    @Suppress("UNUSED_EXPRESSION") refresh

    // month strip: last 6 months
    val stripMonths = (nowK - 5..nowK).toList()
    val firstMonth = payments.minOfOrNull { Dates.ym(Dates.parseUtc(it.d)) } ?: nowK
    val paidByMonth = stripMonths.map { k -> payments.any { Dates.ym(Dates.parseUtc(it.d)) == k } }
    val labels = stripMonths.map { shortMonth(it).substringBefore(' ') }
    val monNamesLong = listOf(
        "январь", "февраль", "март", "апрель", "май", "июнь",
        "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь",
    )

    val year = Dates.today().take(4)
    val inYear = payments.filter { it.d.startsWith(year) }
    val paidYear = inYear.sumOf { it.eur }
    val byYear = payments.groupBy { it.d.take(4) }.mapValues { (_, v) -> v.sumOf { it.eur } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        HeroBand(section = section, dark = dark, subtitle = if (acc.monthly > 0) "${eur(acc.monthly, 2)} в месяц" else null) {
            Spacer(Modifier.height(12.dp))
            PaySwitch(
                current = section,
                onSelect = { model.selectSection(it) },
                dark = dark,
                on = ink,
            )
            Spacer(Modifier.height(16.dp))
            MonthStrip(
                labels = labels,
                paid = paidByMonth,
                before = stripMonths.map { it < firstMonth && !paidByMonth[stripMonths.indexOf(it)] },
                nowIndex = 5,
                onColor = ink,
            )
            if (acc.monthly > 0 && !curPaid) {
                Spacer(Modifier.height(18.dp))
                PrimaryButton(
                    text = "Отметить оплату — ${eur(acc.monthly)}",
                    dark = dark,
                    modifier = Modifier.fillMaxWidth(),
                ) { model.markPaid(section) }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Plate(dark = dark, title = "Итоги") {
                val monName = monNamesLong[Math.floorMod(nowK, 12)].replaceFirstChar { it.uppercase() }
                TpRow(
                    label = monName,
                    value = if (curPaid) "оплачено" else if (acc.monthly > 0) "не оплачено" else "—",
                    sub = if (acc.monthly > 0) "${eur(acc.monthly, 2)} в месяц" else "сумма в месяц не задана",
                    alert = !curPaid && acc.monthly > 0,
                    dark = dark,
                )
                TpRow(
                    label = "Оплачено в $year",
                    value = eur(paidYear),
                    sub = "${inYear.size} " + pluralPayments(inYear.size),
                    dark = dark,
                )
                if (!isRent) {
                    // how much of Nebenkosten is covered by tracked meters
                    val trackedItems = mutableListOf<String>()
                    var tracked = 0.0
                    if (!s.meters.power.nk) {
                        val v = app.homemeters.shared.calc.meterCalc(s.meters.power).months
                            .filter { Math.floorDiv(it.key, 12).toString() == year }
                            .sumOf { it.cost ?: 0.0 }
                        if (v > 0) { tracked += v; trackedItems += "свет ${eur(v)}" }
                    }
                    if (!s.meters.water.nk) {
                        val v = app.homemeters.shared.calc.meterCalc(s.meters.water).months
                            .filter { Math.floorDiv(it.key, 12).toString() == year }
                            .sumOf { it.cost ?: 0.0 }
                        if (v > 0) { tracked += v; trackedItems += "вода ${eur(v)}" }
                    }
                    if (!s.oil.nk) {
                        val oc = app.homemeters.shared.calc.oilCalc(s.oil)
                        val oilPpl = oc.ppl
                        if (oilPpl != null) {
                            val v = oc.months
                                .filter { Math.floorDiv(it.key, 12).toString() == year }
                                .sumOf { it.qty * oilPpl }
                            if (v > 0) { tracked += v; trackedItems += "масло ${eur(v)}" }
                        }
                    }
                    if (trackedItems.isNotEmpty()) {
                        TpRow("Из них по счётчикам", eur(tracked), trackedItems.joinToString(", "), dark = dark)
                        TpRow(
                            "Остальное",
                            eur(kotlin.math.abs(paidYear - tracked)),
                            "мусор, налог, уборка и прочее",
                            dark = dark,
                        )
                    }
                }
            }

            Plate(dark = dark, title = if (curPaid) "Ещё один платёж" else "Другой платёж") {
                if (curPaid) {
                    Text(
                        "За ${monNamesLong[Math.floorMod(nowK, 12)]} уже оплачено.",
                        color = mute, fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormField(
                        label = "Дата", value = pDate, onValueChange = { pDate = it },
                        dark = dark, placeholder = "ГГГГ-ММ-ДД", modifier = Modifier.weight(1f),
                    )
                    FormField(
                        label = "Сумма, €", value = pEur, onValueChange = { pEur = it },
                        dark = dark, decimal = true,
                        placeholder = if (acc.monthly > 0) trimNumStatic(acc.monthly) else null,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                FormField(
                    label = "Комментарий", value = pNote, onValueChange = { pNote = it },
                    dark = dark,
                    placeholder = if (isRent) "например, за декабрь…" else "например, Nachzahlung 2025…",
                )
                if (pErr != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(pErr!!, color = bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Добавить платёж", dark, modifier = Modifier.fillMaxWidth()) {
                    val v = parseNum(pEur)
                    if (v == null) {
                        pErr = "Введите сумму."
                    } else {
                        model.addPayment(section, pDate.trim(), v, pNote)
                        pEur = ""; pNote = ""; pErr = null
                    }
                    refresh++
                }
            }

            Plate(dark = dark, title = "Платежи") {
                if (payments.isEmpty()) {
                    Text("Платежей пока нет.", color = mute, fontSize = 15.sp)
                } else {
                    DataTable(
                        headers = listOf("Дата", "Комментарий", "€", ""),
                        rows = payments.sortedByDescending { Dates.parseUtc(it.d) }.map { p ->
                            listOf(
                                TableCell.Text(shortDate(p.d)),
                                TableCell.Text(p.note, small = true),
                                TableCell.Text(fmt(p.eur, 2)),
                                TableCell.Custom {
                                    if (!p.auto) {
                                        ConfirmDelete(dark = dark) { model.deletePayment(section, p) }
                                    }
                                },
                            )
                        },
                        dark = dark,
                    )
                }
            }

            if (byYear.size > 1) {
                Plate(dark = dark, title = "По годам") {
                    DataTable(
                        headers = listOf("Год", "Оплачено, €"),
                        rows = byYear.keys.sortedDescending().map { y ->
                            listOf(TableCell.Text(y), TableCell.Text(fmt(byYear.getValue(y), 2)))
                        },
                        dark = dark,
                    )
                }
            }

            MonthlyEditor(model, section, acc, dark)
        }
    }
}

private fun pluralPayments(n: Int): String {
    val a = n % 100
    val m = a % 10
    return if (a > 10 && a < 20) "платежей" else if (m == 1) "платёж" else if (m in 2..4) "платежа" else "платежей"
}

@Composable
private fun MonthlyEditor(
    model: AppModel,
    section: Section,
    acc: app.homemeters.shared.model.PaymentAccount,
    dark: Boolean,
) {
    var open by rememberSaveable(section.id) { mutableStateOf(acc.monthly <= 0) }
    var monthly by rememberSaveable(section.id) { mutableStateOf(trimNumStatic(acc.monthly)) }
    var since by rememberSaveable(section.id) { mutableStateOf(acc.since) }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Ежемесячный платёж",
                color = if (dark) C.dPlateInk else C.plateInk,
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            )
            Text(if (open) "▲" else "▼", color = if (dark) C.dPlateInk else C.plateInk, fontSize = 14.sp)
        }
        if (open) {
            Plate(dark = dark) {
                FormField(
                    label = if (section == Section.RENT) "Аренда, € в месяц" else "Предоплата Nebenkosten, € в месяц",
                    value = monthly, onValueChange = { monthly = it },
                    dark = dark, decimal = true,
                )
                Spacer(Modifier.height(12.dp))
                FormField(
                    label = "Плачу каждый месяц, начиная с",
                    value = since, onValueChange = { since = it },
                    dark = dark,
                    placeholder = "ГГГГ-ММ",
                    hint = "Если указать месяц, каждый месяц с него считается оплаченным автоматически. Оставьте пустым, чтобы отмечать оплату самому.",
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Сохранить", dark) {
                    model.saveMonthly(section, parseNum(monthly) ?: 0.0, since.trim())
                }
            }
        }
    }
}
