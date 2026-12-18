package com.adoktl.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val BaseTypography = Typography()

/**
 * Builds Material 3 Expressive typography applying [fontFamily] across every style
 * while keeping crisp display/headline weight hierarchy.
 */
fun adoktlTypography(fontFamily: FontFamily = FontFamily.Default): Typography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = fontFamily),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = fontFamily),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = fontFamily),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = fontFamily)
)

val AdoktlTypography: Typography = adoktlTypography()
