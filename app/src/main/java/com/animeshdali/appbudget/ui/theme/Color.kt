// The palette, taken from the direction: a darkened room after 5pm.
// Input  is nothing; these are the fixed values the app is drawn from.
// Output is a set of colours used only by Theme.kt.
// Nothing outside the theme names a colour. Screens read MaterialTheme.colorScheme, so a
// value changed here changes everywhere, and no screen can drift from the palette.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.ui.graphics.Color

// The neutral ramp, warm rather than grey, so the surfaces read as lamplight on wood and
// not as a switched-off screen. Saturation is kept very low: no step reads as a colour.
internal val Ink0 = Color(0xFF0C0B09)   // below the page, the deepest step
internal val Ink1 = Color(0xFF12100E)   // the page itself
internal val Ink2 = Color(0xFF17150F)   // a raised surface
internal val Ink3 = Color(0xFF1E1B15)   // a raised surface, one step up
internal val Ink4 = Color(0xFF26221B)   // the highest step, used for a pressed row
internal val Ink5 = Color(0xFF2F2A22)   // hairlines and dividers

// Text, three roles and no more.
internal val Cream = Color(0xFFF5F2EE)      // primary
internal val Stone = Color(0xFF9A938B)      // secondary, and every icon
internal val StoneDim = Color(0xFF847E76)   // muted. 4.54:1 on the moment surface, the worst case

// The one accent. Terracotta, the colour of the bars and the date in the reference.
// Used for the primary action, the selection, and the single figure that matters.
internal val Terracotta = Color(0xFFC4663C)
internal val TerracottaDim = Color(0xFF7A3F25)   // the accent's quiet container
internal val OnTerracotta = Color(0xFF1A0E07)    // dark ink on the accent, for contrast

// There is no second accent. The reference pairs terracotta with a deep teal, and the teal
// was tried here and taken out: at 2.93:1 against the surface the gauge sits on it misses
// the 3:1 floor for a graphical object, and a screen with two accents has neither of them
// mean anything. The gauge draws its filled arc in the terracotta above.

// Error, toned down to sit inside the palette rather than shouting out of it.
internal val Rust = Color(0xFFC26451)      // 4.55:1 on the moment surface, the worst case
internal val OnRust = Color(0xFF1A0906)

// The same palette read the other way up, for anyone running their phone in light mode:
// warm paper rather than a warm dark room. The accent darkens so that cream text on it
// still clears 4.5:1.
internal val Paper0 = Color(0xFFFFFFFF)
internal val Paper1 = Color(0xFFFBF8F4)
internal val Paper2 = Color(0xFFF6F2EC)
internal val Paper3 = Color(0xFFF1ECE4)
internal val Paper4 = Color(0xFFEBE5DC)
internal val Paper5 = Color(0xFFD8D0C5)

internal val InkText = Color(0xFF1B1813)
internal val InkTextDim = Color(0xFF554E45)
internal val InkTextMuted = Color(0xFF706961)  // muted. 4.60:1 on the moment surface

internal val TerracottaDeep = Color(0xFF8A4526)
internal val TerracottaPale = Color(0xFFF2DCCF)
internal val RustDeep = Color(0xFF8C3A2A)
