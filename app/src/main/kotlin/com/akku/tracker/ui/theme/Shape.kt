package com.akku.tracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val HeroCardShape = RoundedCornerShape(28.dp)
val ExpressiveCardShape = RoundedCornerShape(24.dp)
val ListItemCardShape = RoundedCornerShape(16.dp)
val PillShape = RoundedCornerShape(999.dp)

val AkkuShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = ListItemCardShape,
    large = ExpressiveCardShape,
    extraLarge = HeroCardShape
)
