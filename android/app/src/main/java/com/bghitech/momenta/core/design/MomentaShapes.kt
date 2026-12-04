package com.bghitech.momenta.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val MomentaSmallShape = RoundedCornerShape(12.dp)
val MomentaMediumShape = RoundedCornerShape(18.dp)
val MomentaLargeShape = RoundedCornerShape(24.dp)
val MomentaRoundShape = RoundedCornerShape(50)

val MomentaMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = MomentaSmallShape,
    medium = MomentaMediumShape,
    large = MomentaLargeShape,
    extraLarge = RoundedCornerShape(30.dp)
)
