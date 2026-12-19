package app.mamenglish.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.mamenglish.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mamenglish.data.settings.ThemeMode

// "Mầm" = sprout: a fresh green primary with a warm amber accent for rewards/streaks.
private val Green10 = Color(0xFF002115)
private val Green30 = Color(0xFF00513A)
private val Green40 = Color(0xFF1B6B50)
private val Green80 = Color(0xFF8BD6B4)
private val Green90 = Color(0xFFA6F2CF)
private val Amber40 = Color(0xFF8A5100)
private val Amber80 = Color(0xFFFFB870)
private val Amber90 = Color(0xFFFFDCBD)
private val Blue40 = Color(0xFF3A5BA9)
private val Blue80 = Color(0xFFB1C5FF)
private val Blue90 = Color(0xFFDAE2FF)

internal val LightColors = lightColorScheme(
    primary = Green40, onPrimary = Color.White, primaryContainer = Green90, onPrimaryContainer = Green10,
    secondary = Amber40, onSecondary = Color.White, secondaryContainer = Amber90, onSecondaryContainer = Color(0xFF2C1600),
    tertiary = Blue40, onTertiary = Color.White, tertiaryContainer = Blue90, onTertiaryContainer = Color(0xFF00174A),
    background = Color(0xFFF6FBF6), surface = Color(0xFFF6FBF6),
    surfaceContainerLow = Color(0xFFF0F5F0), surfaceContainer = Color(0xFFEAEFEA), surfaceContainerHigh = Color(0xFFE4EAE4),
)

internal val DarkColors = darkColorScheme(
    primary = Green80, onPrimary = Color(0xFF003826), primaryContainer = Green30, onPrimaryContainer = Green90,
    secondary = Amber80, onSecondary = Color(0xFF492900), secondaryContainer = Color(0xFF693C00), onSecondaryContainer = Amber90,
    tertiary = Blue80, onTertiary = Color(0xFF002A78), tertiaryContainer = Color(0xFF20438F), onTertiaryContainer = Blue90,
    background = Color(0xFF0F1512), surface = Color(0xFF0F1512),
    surfaceContainerLow = Color(0xFF171D1A), surfaceContainer = Color(0xFF1B211E), surfaceContainerHigh = Color(0xFF252B28),
)

/** Semantic colours not covered by Material roles: answer feedback. */
object Feedback {
    val correct = Color(0xFF2E9E62)
    val wrong = Color(0xFFD64545)
}

/**
 * Be Vietnam Pro: designed for Vietnamese, so stacked diacritics (ầ, ỗ, ữ) sit cleanly in headings.
 * Subset to Latin + Vietnamese, three weights; body text stays on the system face for density.
 */
val BeVietnamPro = FontFamily(
    Font(R.font.be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
    Font(R.font.be_vietnam_pro_bold, FontWeight.Bold),
)

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontFamily = BeVietnamPro, fontWeight = FontWeight.Bold),
        headlineLarge = headlineLarge.copy(fontFamily = BeVietnamPro, fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontFamily = BeVietnamPro, fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontFamily = BeVietnamPro, fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontFamily = BeVietnamPro, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontFamily = BeVietnamPro, fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontFamily = BeVietnamPro, fontWeight = FontWeight.SemiBold),
    )
}

/**
 * Colours for the growth metaphor on Home: completed lessons are leaves on a stem, the current
 * lesson is a bud. Derived from the scheme so dynamic colour keeps working; only the stem is a
 * dedicated token because no Material role is a quiet green-grey in both themes.
 */
@Immutable
data class GrowthColors(
    val leaf: Color,
    val onLeaf: Color,
    val bud: Color,
    val budContainer: Color,
    val onBudContainer: Color,
    val stem: Color,
    val dormant: Color,
)

private val StemLight = Color(0xFFC7DCCF)
private val StemDark = Color(0xFF2C3A33)

private fun growthColors(scheme: androidx.compose.material3.ColorScheme, dark: Boolean, dynamic: Boolean) = GrowthColors(
    leaf = scheme.primary,
    onLeaf = scheme.onPrimary,
    bud = scheme.secondary,
    budContainer = scheme.secondaryContainer,
    onBudContainer = scheme.onSecondaryContainer,
    stem = if (dynamic) scheme.outlineVariant else if (dark) StemDark else StemLight,
    dormant = scheme.onSurfaceVariant.copy(alpha = 0.8f), // ≥4.5:1 on background in both themes
)

private val LocalGrowthColors = staticCompositionLocalOf { growthColors(LightColors, dark = false, dynamic = false) }

/** Spacing scale (8dp grid with 4dp half-steps) and layout limits shared by screens. */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screen = 20.dp
    val maxContent = 600.dp
    val touch = 48.dp
}

object MamTheme {
    val growth: GrowthColors
        @Composable @ReadOnlyComposable get() = LocalGrowthColors.current
}

/** Large, high-contrast headword style used on word cards. */
val WordStyle = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
val IpaStyle = TextStyle(fontSize = 20.sp, letterSpacing = 0.5.sp)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MamTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val dynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colors = when {
        dynamic -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalGrowthColors provides growthColors(colors, dark, dynamic)) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
