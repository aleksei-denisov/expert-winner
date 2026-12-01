package app.homemeters.android.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.homemeters.android.R

/*
 * Typefaces from design-system/home-meters/MASTER.md. Both are OFL-licensed variable
 * fonts (see androidApp/fonts/). Variable fonts pick the weight from the Font() entry.
 *  - Golos Text: body, labels, tables, inputs.
 *  - Unbounded: screen titles, the house total and every big figure.
 */

val GolosText = FontFamily(
    Font(R.font.golos_text, FontWeight.Normal),
    Font(R.font.golos_text, FontWeight.Medium),
    Font(R.font.golos_text, FontWeight.SemiBold),
    Font(R.font.golos_text, FontWeight.Bold),
)

val Unbounded = FontFamily(
    Font(R.font.unbounded, FontWeight.Medium),
    Font(R.font.unbounded, FontWeight.SemiBold),
    Font(R.font.unbounded, FontWeight.Bold),
)
