package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

enum class AppFontStyle {
  VAZIR_AND_SANS,
  VAZIR_ONLY,
  SANS_ONLY,
}

val VazirmatnFamily = FontFamily(Font(R.font.vazirmatn, FontWeight.Normal))
val NotoSansArabicFamily = FontFamily(Font(R.font.noto_sans_arabic, FontWeight.Normal))

fun buildAppTypography(fontStyle: AppFontStyle = AppFontStyle.VAZIR_AND_SANS): Typography {
  val displayFont =
    when (fontStyle) {
      AppFontStyle.VAZIR_AND_SANS -> VazirmatnFamily
      AppFontStyle.VAZIR_ONLY -> VazirmatnFamily
      AppFontStyle.SANS_ONLY -> NotoSansArabicFamily
    }
  val bodyFont =
    when (fontStyle) {
      AppFontStyle.VAZIR_AND_SANS -> NotoSansArabicFamily
      AppFontStyle.VAZIR_ONLY -> VazirmatnFamily
      AppFontStyle.SANS_ONLY -> NotoSansArabicFamily
    }

  return Typography(
    displayLarge =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
      ),
    headlineMedium =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
      ),
    titleLarge =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
      ),
    titleMedium =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
      ),
    titleSmall =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = bodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = bodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
      ),
    bodySmall =
      TextStyle(
        fontFamily = bodyFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = displayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      ),
    labelMedium =
      TextStyle(
        fontFamily = bodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
      ),
    labelSmall =
      TextStyle(
        fontFamily = bodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
      ),
  )
}
