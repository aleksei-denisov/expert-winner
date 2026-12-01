package app.homemeters.android

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import android.app.Activity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import app.homemeters.android.ui.BottomNav
import app.homemeters.android.ui.GolosText
import app.homemeters.android.ui.C
import app.homemeters.android.ui.LoginScreen
import app.homemeters.android.ui.MeterScreen
import app.homemeters.android.ui.OilScreen
import app.homemeters.android.ui.PaymentsScreen
import app.homemeters.android.ui.SettingsButton
import app.homemeters.android.ui.SettingsScreen
import app.homemeters.android.ui.Section
import app.homemeters.android.ui.StatusBar
import app.homemeters.android.ui.SummaryScreen
import app.homemeters.android.ui.appDark
import app.homemeters.android.ui.sectionPalette
import app.homemeters.shared.net.HomeApi
import app.homemeters.shared.repo.StateRepository
import com.russhwolf.settings.SharedPreferencesSettings

/**
 * Base URL of the Cloudflare Worker (the same one that serves the web app).
 * Set it to your real workers.dev address or custom domain.
 */
const val BASE_URL = "https://verbrauch-expert.alex7888.workers.dev"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = getSharedPreferences("home_meters", Context.MODE_PRIVATE)
        val storage = SharedPreferencesSettings(prefs)
        val api = HomeApi(BASE_URL)
        val model = AppModel(StateRepository(api, storage), prefs)

        setContent {
            CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = GolosText)) {
                HomeMetersApp(model)
            }
        }
    }
}

@Composable
fun HomeMetersApp(model: AppModel) {
    val dark = appDark(model.themeMode)
    val loggedIn = model.loggedIn
    val section = model.section

    // Status-bar icons must contrast with the colour behind them: the section hero
    // (or the concrete login page). Navigation icons sit on the black bottom bar.
    val view = LocalView.current
    val heroIsLight = sectionPalette(section, dark).hero.luminance() > 0.5f
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = heroIsLight
            isAppearanceLightNavigationBars = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (dark) C.dPage else C.concrete),
    ) {
        if (!loggedIn) {
            Box(Modifier.fillMaxSize()) {
                LoginScreen(model, dark)
            }
        } else {
            Column(Modifier.weight(1f).fillMaxSize().background(if (dark) C.dPage else C.tintSum)) {
                Box(Modifier.weight(1f)) {
                    if (model.showSettings) {
                        SettingsScreen(model, dark)
                    } else {
                        when (section) {
                            Section.SUM -> SummaryScreen(model, dark)
                            Section.POWER -> MeterScreen(Section.POWER, model, dark)
                            Section.WATER -> MeterScreen(Section.WATER, model, dark)
                            Section.OIL -> OilScreen(model, dark)
                            Section.RENT -> PaymentsScreen(Section.RENT, model, dark)
                            Section.NK -> PaymentsScreen(Section.NK, model, dark)
                        }
                        SettingsButton(
                            section = section,
                            dark = dark,
                            modifier = Modifier.align(Alignment.TopEnd),
                            onClick = { model.openSettings() },
                        )
                    }
                }
                if (!model.showSettings) {
                    StatusBar(model, dark)
                    BottomNav(model, dark)
                }
            }
        }
    }
}
