package app.homemeters.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel

/** Bottom navigation bar: Дом · Свет · Вода · Масло · Платежи (nk shares Платежи). */
@Composable
fun BottomNav(model: AppModel, dark: Boolean) {
    val items = listOf(
        NavItem(Section.SUM, "Дом", C.dPlateMute),
        NavItem(Section.POWER, "Свет", C.power),
        NavItem(Section.WATER, "Вода", C.water),
        NavItem(Section.OIL, "Отопление", C.oil),
        NavItem(Section.RENT, "Платежи", C.rent),
    ).filter { // modules switched off in «Что отслеживать» leave the bar; their data stays
        when (it.section) {
            Section.POWER -> model.moduleOn("power")
            Section.WATER -> model.moduleOn("water")
            Section.OIL -> model.moduleOn("heating")
            Section.RENT -> model.moduleOn("rent") || model.moduleOn("nk")
            else -> model.homeOn
        }
    }
    val shown = model.effectiveSection
    val active = if (shown == Section.NK) Section.RENT else shown
    Row(
        Modifier
            .fillMaxWidth()
            .background(C.navBar)
            .padding(
                top = 8.dp,
                bottom = 8.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            )
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { item ->
            val selected = item.section == active
            val navBg by animateColorAsState(
                if (selected) item.swatch else Color.Transparent,
                label = "navBg",
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(navBg)
                    .clickable { model.selectSection(item.section) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(item.swatch)
                        .then(
                            if (selected) {
                                Modifier.border(2.dp, C.navBar, RoundedCornerShape(3.dp))
                            } else {
                                Modifier
                            },
                        ),
                )
                Text(
                    item.label,
                    color = if (selected && item.swatch.luminanceCompat() > 0.5f) Color.Black else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private fun Color.luminanceCompat(): Float =
    0.299f * red + 0.587f * green + 0.114f * blue

private data class NavItem(val section: Section, val label: String, val swatch: Color)

/** Status toast shown above the bottom bar (web #status). */
@Composable
fun StatusBar(model: AppModel, dark: Boolean) {
    val reduced = rememberReducedMotion()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        AnimatedVisibility(
            visible = model.status.text.isNotEmpty(),
            enter = fadeIn(tween(motionMs(reduced, 260))) +
                slideInVertically(tween(motionMs(reduced, 320), easing = AppEase)) { it / 2 },
            exit = fadeOut(tween(motionMs(reduced, 180))),
        ) {
            StatusToast(
                text = model.status.text,
                kind = model.status.kind,
                dark = dark,
                actionLabel = model.status.actionLabel,
                onAction = { model.runStatusAction() },
            )
        }
    }
}

/** Section hero band: colored top of the screen with the title. */
@Composable
fun HeroBand(
    section: Section,
    dark: Boolean,
    subtitle: String? = null,
    title: String? = null,
    colors: SectionPalette? = null,
    content: @Composable () -> Unit = {},
) {
    val palette = colors ?: sectionPalette(section, dark)
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.hero)
            .padding(
                top = 24.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                start = 20.dp,
                end = 20.dp,
                bottom = 24.dp,
            ),
    ) {
        Text(
            title ?: section.title,
            color = palette.on,
            fontFamily = Unbounded,
            fontSize = 30.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (subtitle != null) {
            Text(
                subtitle,
                color = palette.on,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        content()
    }
}
