package com.akku.tracker.ui.theme

import androidx.compose.ui.graphics.Color
import com.akku.tracker.domain.model.AppUsageColorGroup

val BentoIndigoPrimaryLight = Color(0xFF4D4798)
val BentoOnPrimaryLight = Color(0xFFFFFFFF)
val BentoLavenderContainerLight = Color(0xFFE3DFFF)
val BentoOnLavenderContainerLight = Color(0xFF130B57)

val BentoSlateSecondaryLight = Color(0xFF5C5B71)
val BentoSecondaryContainerLight = Color(0xFFE2E0F9)

val BentoTealTertiaryLight = Color(0xFF39656C)
val BentoTertiaryContainerLight = Color(0xFFBCEBF3)

val BentoSurfaceLight = Color(0xFFF9F8FE)
val BentoSurfaceLowLight = Color(0xFFF2F0FA)
val BentoSurfaceContainerLight = Color(0xFFECE9F6)
val BentoSurfaceHighLight = Color(0xFFE5E2F0)

val BentoIndigoPrimaryDark = Color(0xFFC5C0FF)
val BentoOnPrimaryDark = Color(0xFF1D1567)
val BentoLavenderContainerDark = Color(0xFF352F7E)
val BentoOnLavenderContainerDark = Color(0xFFE3DFFF)

val BentoSlateSecondaryDark = Color(0xFFC6C4DD)
val BentoSecondaryContainerDark = Color(0xFF444359)

val BentoTealTertiaryDark = Color(0xFFA0CFD7)
val BentoTertiaryContainerDark = Color(0xFF1F4D54)

val BentoSurfaceDark = Color(0xFF121218)
val BentoSurfaceLowDark = Color(0xFF1A1922)
val BentoSurfaceContainerDark = Color(0xFF21202B)
val BentoSurfaceHighDark = Color(0xFF2B2A36)

val BatteryChargeGreen = Color(0xFF38A169)
val BatteryChargeGreenDark = Color(0xFF68D391)
val BatteryDischargeCoral = Color(0xFFE05252)
val BatteryDischargeCoralDark = Color(0xFFFC8181)
val DarkBadgePillLight = Color(0xFF343154)
val DarkBadgePillDark = Color(0xFFDAD6FF)

val CategorySystemColor = Color(0xFF607D8B)
val CategorySocialColor = Color(0xFFE91E63)
val CategoryStreamingColor = Color(0xFFFF7043)
val CategoryGamesColor = Color(0xFF7E57C2)
val CategoryNavigationColor = Color(0xFF26A69A)
val CategoryProductivityColor = Color(0xFF42A5F5)
val CategoryOtherColor = Color(0xFFFFB300)

fun categoryColorFor(group: AppUsageColorGroup): Color = when (group) {
    AppUsageColorGroup.SYSTEM -> CategorySystemColor
    AppUsageColorGroup.SOCIAL -> CategorySocialColor
    AppUsageColorGroup.STREAMING -> CategoryStreamingColor
    AppUsageColorGroup.GAMES -> CategoryGamesColor
    AppUsageColorGroup.NAVIGATION -> CategoryNavigationColor
    AppUsageColorGroup.PRODUCTIVITY -> CategoryProductivityColor
    AppUsageColorGroup.OTHER -> CategoryOtherColor
}
