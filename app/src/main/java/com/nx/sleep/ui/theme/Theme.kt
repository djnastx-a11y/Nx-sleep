package com.nx.sleep.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.sleep.R

/** Palette NX Sleep : bleu nuit profond, dégradés violet / indigo / bleu, accents lunaires. */
object Nx {
    val Abyss = Color(0xFF04071A)
    val Night = Color(0xFF070B22)
    val NightUp = Color(0xFF0D1333)
    val Surface = Color(0xFF111940)
    val SurfaceHigh = Color(0xFF18224F)
    val Stroke = Color(0x22B9B4FF)
    val Violet = Color(0xFF8B5CF6)
    val VioletSoft = Color(0xFFA78BFA)
    val Indigo = Color(0xFF6366F1)
    val Blue = Color(0xFF3B82F6)
    val Sky = Color(0xFF7DD3FC)
    val Cyan = Color(0xFF22D3EE)
    val Lavender = Color(0xFFC4B5FD)
    val Moon = Color(0xFFEDE9FE)
    val Text = Color(0xFFEEF0FF)
    val TextDim = Color(0xFFA9AED8)
    val TextMuted = Color(0xFF6E75A8)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
    val Pink = Color(0xFFF472B6)

    val Light = Color(0xFF60A5FA)
    val Moderate = Color(0xFFA78BFA)
    val Loud = Color(0xFFF472B6)

    val brandGradient = Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFF4F46E5), Color(0xFF2563EB)))
    val softGradient = Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF60A5FA)))
    val cardGradient = Brush.linearGradient(listOf(Color(0xFF151D4A), Color(0xFF0F1640)))
    val backdrop = Brush.verticalGradient(listOf(Color(0xFF0B1033), Color(0xFF070B22), Color(0xFF04071A)))
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun manrope(w: Int) = Font(R.font.manrope, weight = FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Manrope = FontFamily(manrope(300), manrope(400), manrope(500), manrope(600), manrope(700), manrope(800))

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W800, fontSize = 56.sp, letterSpacing = (-1.5).sp),
    displayMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W800, fontSize = 44.sp, letterSpacing = (-1).sp),
    displaySmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W700, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W700, fontSize = 30.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W700, fontSize = 26.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W700, fontSize = 22.sp),
    titleLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W700, fontSize = 19.sp),
    titleMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W600, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W600, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W400, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W400, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W400, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W700, fontSize = 15.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.W700, fontSize = 10.5.sp, letterSpacing = 1.sp),
)

private val scheme = darkColorScheme(
    primary = Nx.Violet, onPrimary = Color.White, primaryContainer = Color(0xFF2E1F6B), onPrimaryContainer = Nx.Lavender,
    secondary = Nx.Sky, onSecondary = Nx.Night, secondaryContainer = Color(0xFF173A63), onSecondaryContainer = Nx.Sky,
    tertiary = Nx.Pink, background = Nx.Night, onBackground = Nx.Text, surface = Nx.Surface, onSurface = Nx.Text,
    surfaceVariant = Nx.SurfaceHigh, onSurfaceVariant = Nx.TextDim, surfaceContainer = Nx.Surface, surfaceContainerHigh = Nx.SurfaceHigh,
    surfaceContainerHighest = Color(0xFF1F2A5C), surfaceContainerLow = Nx.NightUp, outline = Color(0xFF3A4378), outlineVariant = Color(0xFF262F63),
    error = Nx.Danger,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
)

/** NX Sleep est une application nocturne : le thème est toujours sombre, quel que soit le réglage système. */
@Composable
fun NxTheme(content: @Composable () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}
