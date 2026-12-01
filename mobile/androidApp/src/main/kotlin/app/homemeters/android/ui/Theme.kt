package app.homemeters.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/* Design tokens from design-system/home-meters/MASTER.md (v2 «Дом из цветных этажей»). */

object C {
    val concrete = Color(0xFFDCDEDF)
    val power = Color(0xFFE8C547)
    val water = Color(0xFF2C5A8C)
    val oil = Color(0xFF9C4422)
    val rent = Color(0xFF2E6A54)
    val nk = Color(0xFF46505E)

    // tints (light page backgrounds)
    val tintSum = Color(0xFFEEEFF0)
    val tintPower = Color(0xFFF6F0DA)
    val tintWater = Color(0xFFE6ECF2)
    val tintOil = Color(0xFFF3E9E4)
    val tintRent = Color(0xFFE5EEEA)
    val tintNk = Color(0xFFE8E9EC)

    // plates
    val plate = Color(0xFFFFFFFF)
    val plateInk = Color(0xFF000000)
    val plateLine = Color(0xFFD5D8DA)
    val plateMute = Color(0xFF3F4549)
    val bad = Color(0xFFC1121F)

    // dark mode
    val dPage = Color(0xFF0E0F10)
    val dPlate = Color(0xFF1C1D1F)
    val dPlateInk = Color(0xFFF2F2F2)
    val dPlateLine = Color(0xFF2F3134)
    val dPlateMute = Color(0xFFC2C6CA)
    val dBad = Color(0xFFFF7A7A)
    val dHeroSum = Color(0xFF26282A)
    val dHeroPower = Color(0xFF3B3212)
    val dHeroWater = Color(0xFF16293F)
    val dHeroOil = Color(0xFF3A1F14)
    val dHeroRent = Color(0xFF16302A)
    val dHeroNk = Color(0xFF23282F)

    // chart bar colors (light / dark lifted tints)
    val barPower = Color(0xFF7A6200)
    val barWater = Color(0xFF2C5A8C)
    val barOil = Color(0xFF9C4422)
    val barRent = Color(0xFF2E6A54)
    val barNk = Color(0xFF46505E)
    val dBarPower = Color(0xFFE8C547)
    val dBarWater = Color(0xFF4D8FE6)
    val dBarOil = Color(0xFFF06A33)
    val dBarRent = Color(0xFF2FB383)
    val dBarNk = Color(0xFF8FA0B8)
    val navBar = Color(0xFF151617)
}

enum class Section(val id: String, val title: String, val navLabel: String) {
    SUM("sum", "Дом", "Дом"),
    POWER("power", "Свет", "Свет"),
    WATER("water", "Вода", "Вода"),
    OIL("oil", "Масло", "Масло"),
    RENT("rent", "Аренда", "Платежи"),
    NK("nk", "Nebenkosten", "Nebenkosten");

    companion object {
        fun byId(id: String): Section = entries.firstOrNull { it.id == id } ?: SUM
    }
}

data class SectionPalette(
    val hero: Color,
    val on: Color,
    val tint: Color,
    val bar: Color,
    val navSwatch: Color,
)

fun sectionPalette(section: Section, dark: Boolean): SectionPalette = when (section) {
    Section.SUM -> SectionPalette(
        hero = if (dark) C.dHeroSum else C.concrete,
        on = if (dark) C.dPlateInk else Color.Black,
        tint = if (dark) C.dPage else C.tintSum,
        bar = if (dark) C.dPlateMute else C.plateInk,
        navSwatch = if (dark) Color(0xFF4A4D50) else Color(0xFF4A4D50),
    )
    Section.POWER -> SectionPalette(
        hero = if (dark) C.dHeroPower else C.power,
        on = if (dark) C.dPlateInk else Color.Black,
        tint = if (dark) C.dPage else C.tintPower,
        bar = if (dark) C.dBarPower else C.barPower,
        navSwatch = C.power,
    )
    Section.WATER -> SectionPalette(
        hero = if (dark) C.dHeroWater else C.water,
        on = Color.White,
        tint = if (dark) C.dPage else C.tintWater,
        bar = if (dark) C.dBarWater else C.barWater,
        navSwatch = C.water,
    )
    Section.OIL -> SectionPalette(
        hero = if (dark) C.dHeroOil else C.oil,
        on = Color.White,
        tint = if (dark) C.dPage else C.tintOil,
        bar = if (dark) C.dBarOil else C.barOil,
        navSwatch = C.oil,
    )
    Section.RENT -> SectionPalette(
        hero = if (dark) C.dHeroRent else C.rent,
        on = Color.White,
        tint = if (dark) C.dPage else C.tintRent,
        bar = if (dark) C.dBarRent else C.barRent,
        navSwatch = C.rent,
    )
    Section.NK -> SectionPalette(
        hero = if (dark) C.dHeroNk else C.nk,
        on = Color.White,
        tint = if (dark) C.dPage else C.tintNk,
        bar = if (dark) C.dBarNk else C.barNk,
        navSwatch = C.nk,
    )
}

/** User-chosen appearance; SYSTEM follows the phone's dark-mode setting. */
enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "Системная"),
    LIGHT("light", "Светлая"),
    DARK("dark", "Тёмная");

    companion object {
        fun byId(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

@Composable
fun appDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
