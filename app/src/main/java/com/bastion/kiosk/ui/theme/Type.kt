package com.bastion.kiosk.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bastion.kiosk.R

/** Figtree for display, titles, sub-headers, buttons and PIN digits; system sans for body (R4). */
private fun figtree(weight: Int) = Font(
    R.font.figtree,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Figtree = FontFamily(figtree(600), figtree(700), figtree(800))

private val Body = FontFamily.Default

/** data-model.md DesignTokens.Type. Material roles are reused so stock components pick them up. */
val BastionTypography = Typography(
    // Extended title bar title.
    displaySmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(800), fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.01).em),
    // PIN digits and big numbers.
    displayMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(700), fontSize = 30.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(700), fontSize = 24.sp, lineHeight = 30.sp),
    // Collapsed title bar title, dialog titles.
    titleLarge = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(700), fontSize = 21.sp, lineHeight = 28.sp),
    // Card titles.
    titleMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(600), fontSize = 17.sp, lineHeight = 24.sp),
    // Group sub-headers.
    titleSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(700), fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.04.em),
    // Buttons.
    labelLarge = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(700), fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.01.em),
    bodyLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
)
