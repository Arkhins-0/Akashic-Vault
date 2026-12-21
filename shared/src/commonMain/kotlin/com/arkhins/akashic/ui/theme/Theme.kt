package com.arkhins.akashic.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.res.Res
import com.arkhins.akashic.res.jakarta
import com.arkhins.akashic.res.jakarta_bold
import com.arkhins.akashic.res.jakarta_semi_bold
import com.arkhins.akashic.vault.AppSettings
import com.arkhins.akashic.vault.DarkMode
import com.arkhins.akashic.vault.ThemeId
import org.jetbrains.compose.resources.Font

/*
 * Arkhime colour themes (from Arkhime-Kotlin res/values/colors.xml). Each theme sets the accent
 * roles; the neutrals are Arkhime's own, so every theme shares the same calm near-black or
 * warm off-white page.
 */
private data class Accent(
    val primary: Long, val onPrimary: Long, val container: Long, val onContainer: Long,
    val secondary: Long, val tertiary: Long,
)

private data class Palette(val dark: Accent, val light: Accent)

/** A theme's accent and the colour on it, dark then light, as ARGB: for the Windows app, which draws its own windows. */
internal fun accentColors(id: ThemeId): List<Long> = palettes.getValue(id).let { listOf(it.dark.primary, it.dark.onPrimary, it.light.primary, it.light.onPrimary) }

private val palettes = mapOf(
    // Calm's own accent: a soft iris, deep enough for white text in light, pale in dark.
    ThemeId.IRIS to Palette(
        Accent(0xFFA5B4FC, 0xFF1E1B4B, 0xFF2A2C55, 0xFFDDE1FF, 0xFF7DD3FC, 0xFFFCD34D),
        Accent(0xFF5154D9, 0xFFFFFFFF, 0xFFECEDFE, 0xFF1E1B5C, 0xFF0284C7, 0xFFB45309),
    ),
    ThemeId.ARKHIME to Palette(
        Accent(0xFFFF4F6D, 0xFF44000F, 0xFF8E0E2B, 0xFFFFD9DF, 0xFFFFB59A, 0xFFFFC768),
        Accent(0xFFC2102F, 0xFFFFFFFF, 0xFFFFD9DF, 0xFF40000E, 0xFF9A4523, 0xFF7C5800),
    ),
    ThemeId.BLUE to Palette(
        Accent(0xFF84CFFF, 0xFF00344C, 0xFF004C6C, 0xFFC7E7FF, 0xFFB6C9D8, 0xFFCCC0E9),
        Accent(0xFF00658E, 0xFFFFFFFF, 0xFFC7E7FF, 0xFF001E2E, 0xFF4F616E, 0xFF62597C),
    ),
    ThemeId.GREEN to Palette(
        Accent(0xFFA6D475, 0xFF1D3700, 0xFF2C5000, 0xFFC1F18E, 0xFFBFCBAD, 0xFFA0CFCC),
        Accent(0xFF426916, 0xFFFFFFFF, 0xFFC1F18E, 0xFF0F2000, 0xFF57624A, 0xFF386664),
    ),
    ThemeId.PURPLE to Palette(
        Accent(0xFFE7B3FF, 0xFF4A1765, 0xFF62307D, 0xFFF6D9FF, 0xFFD3C0D8, 0xFFF5B7B7),
        Accent(0xFF7C4997, 0xFFFFFFFF, 0xFFF6D9FF, 0xFF310049, 0xFF68596D, 0xFF815252),
    ),
    ThemeId.PINK to Palette(
        Accent(0xFFFFAED9, 0xFF610046, 0xFF890064, 0xFFFFD8EA, 0xFFDFBECD, 0xFFF3BA9C),
        Accent(0xFFB30084, 0xFFFFFFFF, 0xFFFFD8EA, 0xFF3C002A, 0xFF715764, 0xFF80543C),
    ),
    ThemeId.MAGENTA to Palette(
        Accent(0xFFFF5DAE, 0xFF5E002D, 0xFF850043, 0xFFFFD8E4, 0xFF91A6FF, 0xFFECB8CE),
        Accent(0xFFBC0064, 0xFFFFFFFF, 0xFFFFD8E4, 0xFF3E001D, 0xFF555D7E, 0xFF7C5265),
    ),
    ThemeId.RED to Palette(
        Accent(0xFFFFB4AA, 0xFF690003, 0xFF930005, 0xFFFFDAD5, 0xFFE7BDB7, 0xFFDFC38C),
        Accent(0xFFC0000A, 0xFFFFFFFF, 0xFFFFDAD5, 0xFF410001, 0xFF775652, 0xFF705C2E),
    ),
    ThemeId.LAVENDER to Palette(
        Accent(0xFFCFBCFF, 0xFF381E72, 0xFF4F378A, 0xFFE9DDFF, 0xFFCBC2DB, 0xFFEFB8C8),
        Accent(0xFF6750A4, 0xFFFFFFFF, 0xFFE9DDFF, 0xFF22005D, 0xFF625B71, 0xFF7E5260),
    ),
    ThemeId.OCEAN to Palette(
        Accent(0xFF4FDAD2, 0xFF003734, 0xFF00504C, 0xFF70F7EF, 0xFFB0CCC9, 0xFFB0C9E7),
        Accent(0xFF006A65, 0xFFFFFFFF, 0xFF70F7EF, 0xFF00201E, 0xFF4A6361, 0xFF48607B),
    ),
    ThemeId.ORANGE to Palette(
        Accent(0xFFFFB343, 0xFF472A00, 0xFF8A4B00, 0xFFFFDDB8, 0xFFFFB59A, 0xFFFFC768),
        Accent(0xFF8F4F00, 0xFFFFFFFF, 0xFFFFDDB8, 0xFF2D1600, 0xFF9A4523, 0xFF7C5800),
    ),
    ThemeId.MONOCHROME to Palette(
        Accent(0xFFE6E1E5, 0xFF1C1B1F, 0xFF48454E, 0xFFF4EFF4, 0xFFC9C5CA, 0xFFAEAAAE),
        Accent(0xFF1C1B1F, 0xFFFFFFFF, 0xFFE6E1E5, 0xFF1C1B1F, 0xFF48454E, 0xFF605D62),
    ),
)

/**
 * The big card at the top of Home: the theme's deep accent, brightening to the right. White text
 * reads on all of it, in light and dark. Iris keeps its own indigo-to-violet.
 */
fun heroGradient(id: ThemeId): List<Color> {
    if (id == ThemeId.IRIS) return listOf(Color(0xFF5B5FEF), Color(0xFF8B7CF6), Color(0xFFA78BFA))
    val p = palettes.getValue(id)
    val deep = Color(p.light.primary)
    val pale = Color(p.dark.primary)
    return listOf(deep, androidx.compose.ui.graphics.lerp(deep, pale, 0.32f), androidx.compose.ui.graphics.lerp(deep, pale, 0.5f))
}

/** The accent swatch shown in the theme picker. */
fun themeSwatch(id: ThemeId, dark: Boolean): Color =
    palettes.getValue(id).let { Color(if (dark) it.dark.primary else it.light.primary) }

/*
 * Calm: cool, quiet neutrals shared by every accent. Cards sit a step brighter than the page
 * (white on light grey; a lifted grey on near-black), told apart by tone, never by shadows.
 */
fun arkhimeColors(id: ThemeId, dark: Boolean, oled: Boolean): ColorScheme {
    val p = palettes.getValue(id)
    return if (dark) {
        val a = p.dark
        val bg = if (oled) Color.Black else Color(0xFF0E1014)
        darkColorScheme(
            primary = Color(a.primary), onPrimary = Color(a.onPrimary),
            primaryContainer = Color(a.container), onPrimaryContainer = Color(a.onContainer),
            secondary = Color(a.secondary), onSecondary = Color(0xFF082F49),
            secondaryContainer = lerp(Color(a.primary), bg, 0.78f), onSecondaryContainer = Color(a.onContainer),
            tertiary = Color(a.tertiary), onTertiary = Color(0xFF3A2C0E),
            tertiaryContainer = lerp(Color(a.tertiary), bg, 0.80f), onTertiaryContainer = Color(a.tertiary),
            background = bg, onBackground = Color(0xFFECEEF2),
            surface = bg, onSurface = Color(0xFFECEEF2),
            surfaceVariant = Color(0xFF22262E), onSurfaceVariant = Color(0xFF9AA2B1),
            surfaceContainerLowest = bg,
            surfaceContainerLow = if (oled) Color(0xFF101114) else Color(0xFF171A20),
            surfaceContainer = if (oled) Color(0xFF15171B) else Color(0xFF1B1F26),
            surfaceContainerHigh = if (oled) Color(0xFF1D2026) else Color(0xFF22262E),
            surfaceContainerHighest = if (oled) Color(0xFF262A31) else Color(0xFF2A2F38),
            outline = Color(0xFF6B7383), outlineVariant = if (oled) Color(0xFF1F2228) else Color(0xFF262A33),
            error = Color(0xFFFF8A9B), onError = Color(0xFF4C0519),
            errorContainer = Color(0xFF3D1520), onErrorContainer = Color(0xFFFFD9DF),
            inverseSurface = Color(0xFFECEEF2), inverseOnSurface = Color(0xFF161A22),
        )
    } else {
        val a = p.light
        val bg = Color(0xFFF5F6F9)
        lightColorScheme(
            primary = Color(a.primary), onPrimary = Color(a.onPrimary),
            primaryContainer = Color(a.container), onPrimaryContainer = Color(a.onContainer),
            secondary = Color(a.secondary), onSecondary = Color.White,
            secondaryContainer = lerp(Color(a.primary), Color.White, 0.86f), onSecondaryContainer = Color(a.onContainer),
            tertiary = Color(a.tertiary), onTertiary = Color.White,
            tertiaryContainer = lerp(Color(a.tertiary), Color.White, 0.86f), onTertiaryContainer = Color(a.tertiary),
            background = bg, onBackground = Color(0xFF161A22),
            surface = bg, onSurface = Color(0xFF161A22),
            surfaceVariant = Color(0xFFE9ECF1), onSurfaceVariant = Color(0xFF5E6675),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF0F2F6),
            surfaceContainer = Color(0xFFECEEF3),
            surfaceContainerHigh = Color(0xFFE7EAF0),
            surfaceContainerHighest = Color(0xFFDFE3EA),
            outline = Color(0xFF8A93A3), outlineVariant = Color(0xFFE4E7EC),
            error = Color(0xFFDC2647), onError = Color.White,
            errorContainer = Color(0xFFFDE7EB), onErrorContainer = Color(0xFF4C0519),
            inverseSurface = Color(0xFF1E222A), inverseOnSurface = Color(0xFFF1F3F6),
        )
    }
}

@Composable
fun jakarta(): FontFamily = FontFamily(
    Font(Res.font.jakarta, FontWeight.Normal),
    Font(Res.font.jakarta_semi_bold, FontWeight.SemiBold),
    Font(Res.font.jakarta_bold, FontWeight.Bold),
)

@Composable
private fun arkhimeTypography(font: FontFamily? = null): Typography {
    val f = font ?: jakarta()
    val base = Typography()
    fun TextStyle.j(weight: FontWeight? = null) = copy(fontFamily = f, fontWeight = weight ?: fontWeight)
    return Typography(
        displayLarge = base.displayLarge.j(FontWeight.Bold),
        displayMedium = base.displayMedium.j(FontWeight.Bold),
        displaySmall = base.displaySmall.j(FontWeight.Bold),
        // Page title: Jakarta Bold 30sp, drawn tight.
        headlineLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp),
        headlineMedium = base.headlineMedium.j(FontWeight.Bold),
        headlineSmall = base.headlineSmall.j(FontWeight.Bold),
        titleLarge = base.titleLarge.j(FontWeight.Bold),
        // Row title: Jakarta Bold 15sp.
        titleMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 21.sp),
        titleSmall = base.titleSmall.j(FontWeight.Bold),
        bodyLarge = base.bodyLarge.j(FontWeight.Normal),
        // Quiet lines: Jakarta Regular, so titles carry the weight.
        bodyMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp),
        labelLarge = base.labelLarge.j(FontWeight.Bold),
        labelMedium = base.labelMedium.j(FontWeight.SemiBold),
        labelSmall = base.labelSmall.j(FontWeight.SemiBold),
    )
}

@Composable
fun AkashicTheme(
    settings: AppSettings,
    dynamicColors: (@Composable (Boolean) -> ColorScheme)?,
    /** Another font for the whole app: the Windows app uses the system's own. Null keeps Plus Jakarta Sans. */
    font: FontFamily? = null,
    /** The living sky's tone when it shows behind the pages, 0 night to 1 day: the cards become glass over it. */
    sky: Float? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (settings.darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.DARK -> true
        DarkMode.LIGHT -> false
    }
    val you = settings.materialYou && dynamicColors != null
    val scheme = when {
        sky != null -> com.arkhins.akashic.ui.skyScheme(
            if (you) dynamicColors!!(false) else arkhimeColors(settings.theme, false, false),
            if (you) dynamicColors!!(true) else arkhimeColors(settings.theme, true, false),
            sky,
        )
        you -> dynamicColors!!(dark).let { if (dark && settings.oled) it.oled() else it }
        else -> arkhimeColors(settings.theme, dark, settings.oled)
    }
    SystemBars(if (sky != null) sky < 0.5f else dark)
    MaterialTheme(colorScheme = scheme, typography = arkhimeTypography(font), content = content)
}

private fun ColorScheme.oled() = copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black)
