package com.loganscott.tamrielledger.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.loganscott.tamrielledger.R
import com.loganscott.tamrielledger.data.Quality

/** Palette: dark tooled leather, aged parchment and tarnished gold, like ESO's menus. */
object Palette {
    val Ink = Color(0xFF100C08)
    val Leather = Color(0xFF1C150F)
    val LeatherHigh = Color(0xFF2A2017)
    val LeatherLine = Color(0xFF3B2D1F)
    val Parchment = Color(0xFFE9DCB8)
    val ParchmentDim = Color(0xFFA8997A)
    val ParchmentFaint = Color(0xFF6F6450)
    val Gold = Color(0xFFD9B558)
    val GoldBright = Color(0xFFF2D98A)
    val GoldDeep = Color(0xFF8E6F2E)
    val Ember = Color(0xFFC0583D)
    val Moss = Color(0xFF94B36A)

    fun quality(q: Quality): Color = when (q) {
        Quality.NORMAL -> Color(0xFF7A6C55)
        Quality.FINE -> Color(0xFF4FB33A)
        Quality.SUPERIOR -> Color(0xFF3F8EE8)
        Quality.EPIC -> Color(0xFFA455E8)
        Quality.LEGENDARY -> Color(0xFFE8C33A)
    }
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int, italic: Boolean = false) = Font(
    resId = res,
    weight = FontWeight(weight),
    style = if (italic) FontStyle.Italic else FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Trajan-style capitals, close to ESO's headings. */
val Cinzel = FontFamily(
    variable(R.font.cinzel, 400),
    variable(R.font.cinzel, 600),
    variable(R.font.cinzel, 700),
)

/** Bookish serif for body text. */
val Garamond = FontFamily(
    variable(R.font.eb_garamond, 400),
    variable(R.font.eb_garamond, 500),
    variable(R.font.eb_garamond, 600),
    variable(R.font.eb_garamond, 700),
)

// Lining numerals so prices line up instead of Garamond's old-style figures.
private const val NUMS = "lnum, pnum"

private fun heading(size: Int, weight: Int = 600, spacing: Double = 0.06) = TextStyle(
    fontFamily = Cinzel, fontWeight = FontWeight(weight), fontSize = size.sp,
    letterSpacing = spacing.em, color = Palette.Gold,
)

private fun body(size: Int, weight: Int = 400) = TextStyle(
    fontFamily = Garamond, fontWeight = FontWeight(weight), fontSize = size.sp,
    fontFeatureSettings = NUMS, color = Palette.Parchment,
)

private val typography = Typography(
    displayLarge = heading(44, 700, 0.02).copy(fontFeatureSettings = NUMS, color = Palette.GoldBright),
    displayMedium = heading(36, 700, 0.02).copy(fontFeatureSettings = NUMS, color = Palette.GoldBright),
    headlineLarge = heading(28, 700),
    headlineMedium = heading(24, 700),
    headlineSmall = heading(20, 600),
    titleLarge = heading(20, 600, 0.03).copy(color = Palette.Parchment),
    titleMedium = heading(16, 600, 0.03).copy(color = Palette.Parchment),
    titleSmall = heading(13, 600, 0.08),
    bodyLarge = body(19),
    bodyMedium = body(17),
    bodySmall = body(15).copy(color = Palette.ParchmentDim),
    labelLarge = heading(14, 700, 0.08),
    labelMedium = heading(12, 600, 0.08),
    labelSmall = heading(11, 600, 0.1).copy(color = Palette.ParchmentDim),
)

private val colors = darkColorScheme(
    primary = Palette.Gold,
    onPrimary = Palette.Ink,
    primaryContainer = Palette.GoldDeep,
    onPrimaryContainer = Palette.GoldBright,
    secondary = Palette.ParchmentDim,
    onSecondary = Palette.Ink,
    secondaryContainer = Palette.LeatherHigh,
    onSecondaryContainer = Palette.Parchment,
    background = Palette.Ink,
    onBackground = Palette.Parchment,
    surface = Palette.Leather,
    onSurface = Palette.Parchment,
    surfaceVariant = Palette.LeatherHigh,
    onSurfaceVariant = Palette.ParchmentDim,
    surfaceContainer = Palette.Leather,
    surfaceContainerHigh = Palette.LeatherHigh,
    surfaceContainerHighest = Palette.LeatherHigh,
    surfaceContainerLow = Palette.Leather,
    outline = Palette.GoldDeep,
    outlineVariant = Palette.LeatherLine,
    error = Palette.Ember,
)

@Composable
fun TamrielTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
