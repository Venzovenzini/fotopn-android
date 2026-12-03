package com.fotopn.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.fotopn.app.R

/** Tokens del sistema de diseño "Industry" usado en el lienzo de FotoPN. */
object C {
    val Bg = Color(0xFFF2F2F3)
    val Surface = Color(0xFFE9E9EA)
    val Text = Color(0xFF1D1F20)
    val Divider = Color(0x291D1F20) // texto al 16 %
    val Mark = Color(0x8C1D1F20) // texto al 55 %

    val Accent = Color(0xFF5980A6)
    val Accent100 = Color(0xFFEEF6FF)
    val Accent300 = Color(0xFFB5D9FD)
    val Accent400 = Color(0xFF94BCE3)
    val Accent700 = Color(0xFF416180)
    val Accent800 = Color(0xFF2C455D)
    val Accent900 = Color(0xFF1D2D3D)

    val N100 = Color(0xFFF5F5F8)
    val N200 = Color(0xFFE7E7EA)
    val N300 = Color(0xFFD4D4D7)
    val N400 = Color(0xFFB7B7BA)
    val N500 = Color(0xFF98989B)
    val N700 = Color(0xFF5D5D60)
    val N800 = Color(0xFF424244)
    val N900 = Color(0xFF2B2B2D)

    val Online = Color(0xFF4F9A6A)
    val Offline = Color(0xFFE0A44A)
    val Error = Color(0xFF9B3B2E)

    val CameraBg = Color(0xFF000000)
    val ViewerBg = Color(0xFF101315)
    val OnDark = Color(0xFFF2F2F3)
    val StripeA = Color(0xFF2C455D)
    val StripeB = Color(0xFF253A4F)
}

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_regular, FontWeight.Normal),
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
)

/** Titulares: Barlow Condensed 600. */
fun heading(size: Int, letterSpacing: TextUnit = TextUnit.Unspecified, lineHeight: TextUnit = TextUnit.Unspecified) = TextStyle(
    fontFamily = BarlowCondensed,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    letterSpacing = letterSpacing,
    lineHeight = lineHeight,
)

/** Texto: Barlow. */
fun body(size: Float, weight: FontWeight = FontWeight.Normal, tabular: Boolean = false) = TextStyle(
    fontFamily = Barlow,
    fontWeight = weight,
    fontSize = size.sp,
    fontFeatureSettings = if (tabular) "tnum" else null,
)

/** Rótulo en mayúsculas con espaciado, como "ARCHIVO" o "CARPETA". */
fun kicker(size: Float = 11f) = TextStyle(
    fontFamily = Barlow,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    letterSpacing = 0.1.em,
)

@Composable
fun FotoPnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Accent,
            onPrimary = C.Bg,
            background = C.Bg,
            onBackground = C.Text,
            surface = C.Bg,
            onSurface = C.Text,
        ),
        typography = Typography(bodyLarge = body(15f), bodyMedium = body(14f)),
        content = content,
    )
}
