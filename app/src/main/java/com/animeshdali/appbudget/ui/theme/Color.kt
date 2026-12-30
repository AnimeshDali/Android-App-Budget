// The palette: cool slate and chalk, with the warm colours of a danphe's neck and tail.
// Input  is nothing; these are the fixed values the app is drawn from.
// Output is a set of colours used by Theme.kt and by the danphe in the backdrop.
// Nothing outside the theme names a colour. Screens read MaterialTheme.colorScheme, so a
// value changed here changes everywhere, and no screen can drift from the palette.
//
// WashContrastTest measures the text colours set on the page and on the hero, in both themes, and
// fails if one drops below 4.5:1, with or without the bird painted faintly behind it.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.ui.graphics.Color

// The neutral ramp, cool rather than warm, like the high places a
// danphe lives in. Saturation is kept very low: no step
// reads as a colour of its own.
internal val Slate0 = Color(0xFF090D10)   // below the page, the deepest step
internal val Slate1 = Color(0xFF0E1418)   // the page itself
internal val Slate2 = Color(0xFF131A1F)   // a raised surface
internal val Slate3 = Color(0xFF192227)   // a raised surface, one step up
internal val Slate4 = Color(0xFF202B31)   // the highest step, used for a pressed row
internal val Slate5 = Color(0xFF2A363D)   // hairlines and dividers

// Text, three roles and no more. Measured against Slate2, the worse of the two surfaces.
internal val Chalk = Color(0xFFEEF3F6)    // primary
internal val Mist = Color(0xFF9DAFBA)     // secondary, and every icon
internal val MistDim = Color(0xFF8597A3)  // muted, for outlines only

// The one accent, taken from the bird: the warm gold of its neck.
// Used for the primary action, the selection, and the single figure that matters.
internal val Ochre = Color(0xFFD9A03C)
internal val OchreDim = Color(0xFF7A5A1C)   // the accent's quiet container
internal val OnOchre = Color(0xFF180F02)    // dark ink on the accent

// The big buttons are painted like the bird and, like it, are the same in light and dark.
// Orange is for the lock and for whatever has been chosen in a question. Teal is for the rest.
internal val ButtonOrange = Color(0xFFE8892B)
internal val ButtonOrangeLip = Color(0xFF9C4F16)
internal val ButtonTeal = Color(0xFF2A6076)
internal val ButtonTealLip = Color(0xFF163848)
// Red is for the cross that shuts a question, and nothing else.
internal val ButtonRed = Color(0xFFC23B29)
internal val ButtonRedLip = Color(0xFF6E1B12)

// Error, the red of the bird's neck, toned to sit inside the palette.
internal val Nape = Color(0xFFF0907F)
internal val OnNape = Color(0xFF1A0705)

// The same palette read the other way up, for anyone running their phone in light mode:
// pale paper rather than slate. The accent darkens so
// that white on it still clears 4.5:1.
internal val Paper0 = Color(0xFFFFFFFF)
internal val Paper1 = Color(0xFFFAFCFD)
internal val Paper2 = Color(0xFFF4F8FA)
internal val Paper3 = Color(0xFFEDF3F6)
internal val Paper4 = Color(0xFFE4ECF1)
internal val Paper5 = Color(0xFFCBD9E1)

internal val SlateText = Color(0xFF10181D)
internal val SlateTextDim = Color(0xFF46545D)
internal val SlateTextMuted = Color(0xFF5E6D77)  // for outlines only

internal val OchreDeep = Color(0xFF6B460A)
internal val OchrePale = Color(0xFFF7E8C8)
internal val NapeDeep = Color(0xFF8A2419)

// One colour for each activity, in the order they are handed out, for each theme. They were
// chosen by measuring: any two that sit side by side stay apart for people who are red-green
// colour blind, and every one clears 3:1 against the pop-ups. Change the order and that has to be
// measured again.
internal val ActivityOnDark = listOf(
    Color(0xFFD97B1E), Color(0xFF1F9FA8), Color(0xFF5E9E2E), Color(0xFFB65AD6),
    Color(0xFFE0607E), Color(0xFF8A6CF0), Color(0xFFA8902A), Color(0xFF4F80EE),
)
internal val ActivityOnLight = listOf(
    Color(0xFFB0560C), Color(0xFF007FA0), Color(0xFF467A1C), Color(0xFF9A3FBE),
    Color(0xFFC23A5C), Color(0xFF6C4CD8), Color(0xFF7E6A10), Color(0xFF2F62D0),
)

// Time over the usual, on the graphs.
internal val OverOnDark = Color(0xFFD0452F)
internal val OverOnLight = Color(0xFFB3301F)

// ---------------------------------------------------------------------------------------
// The bird
// ---------------------------------------------------------------------------------------
// These draw a picture and never a state. They are the same in both themes, because paint
// does not change colour when the paper does.
internal val BirdVelvet = Color(0xFF2B3354)
internal val BirdGreen = Color(0xFF1F9A63)
internal val BirdRed = Color(0xFFD0402B)
internal val BirdOrange = Color(0xFFEE8A2C)
internal val BirdYellow = Color(0xFFC9CF45)
internal val BirdTeal = Color(0xFF1FA796)
internal val BirdBlue = Color(0xFF2F74DE)
internal val BirdViolet = Color(0xFF6B45CC)
internal val BirdMagenta = Color(0xFFA443BE)
internal val BirdFlight = Color(0xFF35406A)
internal val BirdCopper = Color(0xFFCB6B33)
internal val BirdCopperPale = Color(0xFFE39257)
internal val BirdSkin = Color(0xFF4FB4E0)
internal val BirdHorn = Color(0xFF9C9284)
internal val BirdLeg = Color(0xFFA0917C)
internal val PostBark = Color(0xFF8D7760)
internal val PostMoss = Color(0xFF84994A)
internal val EyeWhite = Color(0xFFF6F8F8)
internal val EyeIris = Color(0xFF8A4B22)
internal val EyeDark = Color(0xFF151A1E)
internal val BirdInk = Color(0xFF0B0F14)
