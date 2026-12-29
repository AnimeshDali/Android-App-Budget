// The palette, read off a watercolour of a rooster on a pole.
// Input  is nothing; these are the fixed values the app is drawn from.
// Output is a set of colours used by Theme.kt and by the rooster in the backdrop.
// Nothing outside the theme names a colour. Screens read MaterialTheme.colorScheme, so a
// value changed here changes everywhere, and no screen can drift from the palette.
//
// WashContrastTest measures the text colours set on the page and on the hero, in both themes, and
// fails if one drops below 4.5:1, with or without the bird painted faintly behind it.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.ui.graphics.Color

// The neutral ramp, cool rather than warm, because the painting's ground is the blue-grey
// of cold-press paper and its shadows are slate. Saturation is kept very low: no step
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

// The one accent, taken from the bird's own body: the warm ochre of its neck and chest.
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

// Error, taken from the bird's comb and toned down to sit inside the palette.
internal val Comb = Color(0xFFF0907F)
internal val OnComb = Color(0xFF1A0705)

// The same palette read the other way up, for anyone running their phone in light mode:
// the paper the painting is on rather than the slate of its shadows. The accent darkens so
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
internal val CombDeep = Color(0xFF8A2419)

// ---------------------------------------------------------------------------------------
// The bird
// ---------------------------------------------------------------------------------------
// These draw a picture and never a state. They are the same in both themes, because paint
// does not change colour when the paper does.
internal val FeatherDeep = Color(0xFF2F6B82)
internal val FeatherMid = Color(0xFF4E7F8E)
internal val FeatherPale = Color(0xFF7FA8B4)
internal val FeatherMint = Color(0xFF6FB3A2)
internal val BodyWarm = Color(0xFFF0CB5E)
internal val BodyShade = Color(0xFFDDA03C)
internal val CombRed = Color(0xFFC8372C)
internal val PoleTan = Color(0xFFBE9A6E)
internal val TwineBrown = Color(0xFF80603F)
internal val EyeWhite = Color(0xFFF6F8F8)
internal val EyeDark = Color(0xFF151A1E)
internal val BirdInk = Color(0xFF10161A)
