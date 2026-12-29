// The type scale. One serif for the figures that matter, the system sans for everything else.
// Input  is nothing; these are the fixed styles the app is set in.
// Output is a Typography, read through MaterialTheme.typography.
// Only the moment gets the serif. Spreading a display face over a whole interface is how a
// screen stops being readable, so the hierarchy below is carried by size and colour.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.animeshdali.appbudget.R

// Instrument Serif, SIL Open Font License 1.1. The licence cannot live next to the font,
// because res/font/ accepts only .xml, .ttf, .ttc and .otf and the build fails on anything
// else. It is at assets/licenses/instrument_serif_OFL.txt instead, which ships inside the
// APK, so the licence does accompany the font as it requires.
val InstrumentSerif = FontFamily(Font(R.font.instrument_serif, FontWeight.Normal))

// Figures line up in a column and a changing number does not shift the layout.
private const val TABULAR = "tnum"

val AppTypography = Typography(
    // The moment: the time left, and nothing else in the app.
    displayLarge = TextStyle(
        fontFamily = InstrumentSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 72.sp,
        lineHeight = 76.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = TABULAR,
    ),
    // A figure inside a row, such as the week's total.
    displaySmall = TextStyle(
        fontFamily = InstrumentSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontFeatureSettings = TABULAR,
    ),
    // A figure inside a control, such as a budget. Smaller than the week's total, so a
    // placeholder never outweighs the label beside it.
    headlineMedium = TextStyle(
        fontFamily = InstrumentSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontFeatureSettings = TABULAR,
    ),
    // The screen title.
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    // The label on a control, a little heavier than body text so it heads what it names.
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    // A row's own title.
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    // Supporting text under a row.
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    // Buttons.
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    // A section header. Wide tracking at a small size, the way the reference sets its
    // secondary lines. Tracking is positive, never negative, so it stays readable.
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.2.sp,
    ),
    // Meta and captions.
    labelSmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = TABULAR,
    ),
)
