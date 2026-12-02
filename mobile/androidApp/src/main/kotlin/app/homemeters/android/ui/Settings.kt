package app.homemeters.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel
import app.homemeters.android.BASE_URL

/** Gear-style entry point, drawn over the top-right corner of every section screen. */
@Composable
fun SettingsButton(section: Section, dark: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = sectionPalette(section, dark)
    Box(
        modifier
            .statusBarsPadding()
            .padding(12.dp)
            .size(44.dp)
            .clip(CircleShape)
            .background(palette.hero)
            .border(1.5.dp, palette.on.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SlidersIcon(color = palette.on, modifier = Modifier.size(20.dp))
    }
}

/** Three sliders with knobs, drawn (no emoji or font glyphs). */
@Composable
private fun SlidersIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        val knob = 3.dp.toPx()
        listOf(0.2f to 0.3f, 0.5f to 0.72f, 0.8f to 0.42f).forEach { (yF, xF) ->
            val y = size.height * yF
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(color, radius = knob, center = Offset(size.width * xF, y))
        }
    }
}

@Composable
fun SettingsScreen(model: AppModel, dark: Boolean) {
    BackHandler { model.closeSettings() }

    val palette = sectionPalette(Section.SUM, dark)
    val mute = if (dark) C.dPlateMute else C.plateMute
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "—"
    }
    val server = BASE_URL.removePrefix("https://")

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(palette.hero)
                .padding(
                    top = 12.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                    start = 20.dp,
                    end = 20.dp,
                    bottom = 24.dp,
                ),
        ) {
            TextButton(
                onClick = { model.closeSettings() },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
            ) {
                Text("Назад", color = palette.on, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Настройки",
                color = palette.on,
                fontFamily = Unbounded,
                fontSize = 30.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Внешний вид, аккаунт и сведения о приложении.",
                color = palette.on,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Plate(dark = dark, title = "Оформление") {
                Text(
                    "Тема меняет цвета всех экранов. «Системная» следует за настройками телефона.",
                    color = mute,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(12.dp))
                ThemeSegmented(
                    selected = model.themeMode,
                    dark = dark,
                    onSelect = { model.selectTheme(it) },
                )
            }

            if (model.setupEnabled) {
                Plate(dark = dark, title = "Что отслеживать") {
                    Text(
                        "Выберите разделы и тип жилья. Данные скрытых разделов не удаляются.",
                        color = mute,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    GhostButton(
                        text = "Изменить",
                        dark = dark,
                        onClick = { model.openSetup() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Plate(dark = dark, title = "Отопление") {
                Text(
                    if (model.demo) {
                        "Демо-аккаунт: выберите тип, чтобы посмотреть экран. Здесь ничего не сохраняется."
                    } else {
                        "Чем вы отапливаете. Выбор сохраняется на этом телефоне."
                    },
                    color = mute,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(12.dp))
                HeatingPicker(selected = model.heatingTypes.orEmpty(), dark = dark) { model.chooseHeating(it) }
            }

            Plate(dark = dark, title = "Аккаунт") {
                Text(
                    if (model.localMode) {
                        "Вы работаете без аккаунта: данные только на этом телефоне. Создайте аккаунт или войдите — они перенесутся на сервер и появятся на других устройствах."
                    } else {
                        "Выход завершит сеанс на этом телефоне."
                    },
                    color = mute,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(12.dp))
                GhostButton(
                    text = if (model.localMode) "Создать аккаунт или войти" else "Выйти из аккаунта",
                    dark = dark,
                    onClick = { model.logout() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Plate(dark = dark, title = "О приложении") {
                InfoRow(label = "Версия", value = version, dark = dark, mute = mute)
                Spacer(Modifier.height(12.dp))
                InfoRow(label = "Сервер", value = server, dark = dark, mute = mute)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, dark: Boolean, mute: Color) {
    Column {
        Text(label, color = mute, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(value, color = if (dark) C.dPlateInk else C.plateInk, fontSize = 16.sp, lineHeight = 22.sp)
    }
}

/** Three-way pill: Системная / Светлая / Тёмная. The selected segment animates its colours. */
@Composable
fun ThemeSegmented(selected: ThemeMode, dark: Boolean, onSelect: (ThemeMode) -> Unit) {
    val track = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val ink = if (dark) C.dPlateInk else C.plateInk
    val onInk = if (dark) C.dPlate else C.plate
    Row(
        Modifier
            .fillMaxWidth()
            .background(track, RoundedCornerShape(999.dp))
            .padding(4.dp),
    ) {
        ThemeMode.entries.forEach { mode ->
            val isSelected = mode == selected
            val bg by animateColorAsState(
                if (isSelected) ink else Color.Transparent,
                label = "themeSegBg",
            )
            val fg by animateColorAsState(
                if (isSelected) onInk else ink,
                label = "themeSegFg",
            )
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .clickable { onSelect(mode) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(mode.label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
