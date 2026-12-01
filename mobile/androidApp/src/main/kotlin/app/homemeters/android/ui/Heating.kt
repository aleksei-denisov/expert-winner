package app.homemeters.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel

/**
 * Heating types the user can pick (docs/heating-plan.md). [ready] is true when the type has a
 * measuring screen; the others can be chosen and are kept, but show "coming soon" until phase 3.
 */
enum class HeatingType(val id: String, val label: String, val hint: String, val ready: Boolean) {
    OIL("oil", "Масло", "Heizöl · бак и щуп", ready = true),
    GAS("gas", "Газ", "Erdgas · счётчик м³", ready = false),
    PELLETS("pellets", "Пеллеты", "Pellets · поставки", ready = false),
    HEAT_PUMP("heatpump", "Тепловой насос", "Wärmepumpe · счётчик кВт·ч", ready = false),
    DISTRICT("district", "Центральное", "Fernwärme · счётчик", ready = false),
    ALLOCATORS("allocators", "Радиаторы", "Heizkostenverteiler · единицы", ready = false),
    OTHER("other", "Другое", "Ручной счётчик", ready = false);

    companion object {
        fun byId(id: String): HeatingType? = entries.firstOrNull { it.id == id }
    }
}

/** Multi-select grid of heating types, used in onboarding and in Settings. */
@Composable
fun HeatingPicker(selected: List<HeatingType>, dark: Boolean, onChange: (List<HeatingType>) -> Unit) {
    val all = HeatingType.entries
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        all.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { type ->
                    val on = type in selected
                    HeatingCard(type = type, selected = on, dark = dark, modifier = Modifier.weight(1f)) {
                        onChange(all.filter { t -> if (t == type) !on else t in selected })
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeatingCard(
    type: HeatingType,
    selected: Boolean,
    dark: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val ink = if (dark) C.dPlateInk else C.plateInk
    val onInk = if (dark) C.dPlate else C.plate
    val mute = if (dark) C.dPlateMute else C.plateMute
    val edge = if (dark) C.dPlateLine else C.plateLine
    val fill by animateColorAsState(if (selected) ink else Color.Transparent, label = "heatFill")
    val fg by animateColorAsState(if (selected) onInk else ink, label = "heatFg")
    val sub by animateColorAsState(if (selected) onInk.copy(alpha = 0.82f) else mute, label = "heatSub")
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .border(1.5.dp, if (selected) Color.Transparent else edge, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Text(type.label, color = fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(type.hint, color = sub, fontSize = 13.sp, lineHeight = 17.sp)
        if (!type.ready) {
            Spacer(Modifier.height(8.dp))
            Text("учёт скоро", color = sub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** First run: "Чем вы отапливаете?". Shown once per device when the account has no heating data yet. */
@Composable
fun OnboardingScreen(model: AppModel, dark: Boolean) {
    var selected by remember { mutableStateOf<List<HeatingType>>(emptyList()) }
    val ink = if (dark) C.dPlateInk else C.plateInk
    val mute = if (dark) C.dPlateMute else C.plateMute

    Column(
        Modifier
            .fillMaxSize()
            .background(if (dark) C.dPage else C.concrete)
            .verticalScroll(rememberScrollState())
            .padding(
                top = 40.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                start = 20.dp,
                end = 20.dp,
                bottom = 24.dp,
            ),
    ) {
        Text(
            "Чем вы отапливаете?",
            color = ink,
            fontFamily = Unbounded,
            fontSize = 28.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Можно выбрать несколько. Потом это меняется в Настройках.",
            color = mute,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(20.dp))
        HeatingPicker(selected = selected, dark = dark) { selected = it }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(
            text = "Продолжить",
            dark = dark,
            enabled = selected.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { model.chooseHeating(selected) }
        Spacer(Modifier.height(8.dp))
        GhostButton(
            text = "Пропустить",
            dark = dark,
            onClick = { model.chooseHeating(emptyList<HeatingType>()) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The Отопление tab when oil is not among the chosen types. Says what is chosen and when
 * the measuring screen arrives. Nothing is lost: the choice stays until it is changed.
 */
@Composable
fun HeatingPlaceholder(types: List<HeatingType>, dark: Boolean) {
    val pending = types.filter { !it.ready }
    val text = when {
        types.isEmpty() -> "Тип отопления пока не выбран. Его можно указать в Настройках."
        pending.isEmpty() -> "Экран отопления готовится."
        else -> "Учёт для «${pending.joinToString(" и ") { it.label }}» появится в следующем обновлении. Ваш выбор сохранён."
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        HeroBand(section = Section.OIL, dark = dark, title = "Отопление", subtitle = types.joinToString { it.label }.ifEmpty { null })
        Column(Modifier.padding(16.dp)) {
            Plate(dark = dark, title = "Скоро") {
                Text(
                    text,
                    color = if (dark) C.dPlateInk else C.plateInk,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
            }
        }
    }
}
