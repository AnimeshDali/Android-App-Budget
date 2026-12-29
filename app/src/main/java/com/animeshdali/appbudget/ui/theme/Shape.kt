// The corner radii, following the nested-radius rule: an inner radius equals the outer
// minus the padding between them, never below 4dp.
// Input  is nothing.
// Output is a Shapes, read through MaterialTheme.shapes.
// The reference's tiles are rounded squares rather than pills, so nothing here is a pill.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),    // inside a 16dp surface with 12dp padding
    small = RoundedCornerShape(8.dp),         // controls
    medium = RoundedCornerShape(12.dp),       // rows and tiles
    large = RoundedCornerShape(16.dp),        // the one surface that holds the moment
    extraLarge = RoundedCornerShape(28.dp),   // sheets
)
