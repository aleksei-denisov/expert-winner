package app.homemeters.android.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.shared.calc.HISTORY_START
import app.homemeters.shared.model.AbschlagEntry
import app.homemeters.shared.model.TariffEntry

/** "From which date" and "this is a correction" of a tariff form. */
@Composable
fun TariffSinceFields(
    since: String,
    onSince: (String) -> Unit,
    fix: Boolean,
    onFix: (Boolean) -> Unit,
    error: String?,
    dark: Boolean,
) {
    FormField(label = "Новые цены действуют с (ГГГГ-ММ-ДД)", value = since, onValueChange = onSince, dark = dark)
    LabeledCheckbox("Это исправление ошибки: пересчитать и прошлые месяцы", fix, dark, onFix)
    if (error != null) Text(error, color = if (dark) C.dBad else C.bad, fontSize = 14.sp)
}

/** Price and Abschlag history, newest first. [onDelete] gets the date and whether it is an Abschlag entry. */
@Composable
fun TariffHistory(
    tariffs: List<TariffEntry>,
    abschlags: List<AbschlagEntry>,
    priceUnit: String,
    dark: Boolean,
    onDelete: (String, Boolean) -> Unit,
) {
    fun since(d: String) = if (d == HISTORY_START) "начала" else shortDate(d)
    val ink = if (dark) C.dPlateInk else C.plateInk
    if (tariffs.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text("История цен", color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        DataTable(
            headers = listOf("С", "Цена, $priceUnit", "Grundpreis, €", ""),
            rows = tariffs.sortedByDescending { it.d }.map { e ->
                listOf(
                    TableCell.Text(since(e.d)),
                    TableCell.Text(fmt(e.price, if (priceUnit == "ct") 2 else 3)),
                    TableCell.Text(fmt(e.base, 2)),
                    TableCell.Custom { ConfirmDelete(dark = dark) { onDelete(e.d, false) } },
                )
            },
            dark = dark,
        )
    }
    if (abschlags.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text("История Abschlag", color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        DataTable(
            headers = listOf("С", "€ в месяц", ""),
            rows = abschlags.sortedByDescending { it.d }.map { e ->
                listOf(
                    TableCell.Text(since(e.d)),
                    TableCell.Text(fmt(e.eur, 2)),
                    TableCell.Custom { ConfirmDelete(dark = dark) { onDelete(e.d, true) } },
                )
            },
            dark = dark,
        )
    }
}
