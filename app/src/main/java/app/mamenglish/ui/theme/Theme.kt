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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Large, high-contrast headword style used on word cards. */
val WordStyle = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
val IpaStyle = TextStyle(fontSize = 20.sp, letterSpacing = 0.5.sp)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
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
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
}
