package ch.rhenosys.docket.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ch.rhenosys.docket.data.LightTint
import ch.rhenosys.docket.data.ThemeMode

/** Light theme with a subtle sage-green tint. */
private val LightGreen = lightColorScheme(
    primary = Color(0xFF3E7C74),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE6E0),
    onPrimaryContainer = Color(0xFF0F2D29),
    secondary = Color(0xFF56756F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E7E2),
    onSecondaryContainer = Color(0xFF13302B),
    tertiary = Color(0xFF5A6F8A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD8E3F2),
    onTertiaryContainer = Color(0xFF15253A),
    background = Color(0xFFF3F7F5),
    onBackground = Color(0xFF1A1F1E),
    surface = Color(0xFFF3F7F5),
    onSurface = Color(0xFF1A1F1E),
    surfaceVariant = Color(0xFFDEE8E4),
    onSurfaceVariant = Color(0xFF47524F),
    surfaceTint = Color(0xFF3E7C74),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF3F0),
    surfaceContainer = Color(0xFFE7EFEB),
    surfaceContainerHigh = Color(0xFFE1EAE6),
    surfaceContainerHighest = Color(0xFFDBE5E0),
    outline = Color(0xFF74817D),
    outlineVariant = Color(0xFFC4D0CC),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF2B3230),
    inverseOnSurface = Color(0xFFEDF2F0),
    inversePrimary = Color(0xFFA2D0C6),
)

/** Light theme with a subtle misty-blue tint. */
private val LightBlue = lightColorScheme(
    primary = Color(0xFF41698A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2E3F1),
    onPrimaryContainer = Color(0xFF0F2639),
    secondary = Color(0xFF5A6E7E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE5EE),
    onSecondaryContainer = Color(0xFF16242F),
    tertiary = Color(0xFF4F7A70),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD3E8E2),
    onTertiaryContainer = Color(0xFF102B25),
    background = Color(0xFFF3F6F9),
    onBackground = Color(0xFF1A1D20),
    surface = Color(0xFFF3F6F9),
    onSurface = Color(0xFF1A1D20),
    surfaceVariant = Color(0xFFDDE5EC),
    onSurfaceVariant = Color(0xFF465260),
    surfaceTint = Color(0xFF41698A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF2F6),
    surfaceContainer = Color(0xFFE7EDF2),
    surfaceContainerHigh = Color(0xFFE1E8EE),
    surfaceContainerHighest = Color(0xFFDBE3EA),
    outline = Color(0xFF74808C),
    outlineVariant = Color(0xFFC3CDD6),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF2C3136),
    inverseOnSurface = Color(0xFFEDF1F5),
    inversePrimary = Color(0xFFA9CBE8),
)

/** Dark theme in plain, neutral grays. */
private val DarkGray = darkColorScheme(
    primary = Color(0xFFD4D4D4),
    onPrimary = Color(0xFF1E1E1E),
    primaryContainer = Color(0xFF3C3C3C),
    onPrimaryContainer = Color(0xFFE8E8E8),
    secondary = Color(0xFFB4B4B4),
    onSecondary = Color(0xFF1E1E1E),
    secondaryContainer = Color(0xFF363636),
    onSecondaryContainer = Color(0xFFE2E2E2),
    tertiary = Color(0xFFBDBDBD),
    onTertiary = Color(0xFF1E1E1E),
    tertiaryContainer = Color(0xFF3A3A3A),
    onTertiaryContainer = Color(0xFFE4E4E4),
    background = Color(0xFF161616),
    onBackground = Color(0xFFE4E4E4),
    surface = Color(0xFF161616),
    onSurface = Color(0xFFE4E4E4),
    surfaceVariant = Color(0xFF2E2E2E),
    onSurfaceVariant = Color(0xFFABABAB),
    surfaceTint = Color(0xFF9E9E9E),
    surfaceContainerLowest = Color(0xFF101010),
    surfaceContainerLow = Color(0xFF1C1C1C),
    surfaceContainer = Color(0xFF212121),
    surfaceContainerHigh = Color(0xFF292929),
    surfaceContainerHighest = Color(0xFF323232),
    outline = Color(0xFF707070),
    outlineVariant = Color(0xFF3D3D3D),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    inverseSurface = Color(0xFFE4E4E4),
    inverseOnSurface = Color(0xFF2A2A2A),
    inversePrimary = Color(0xFF505050),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isAppInDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun DocketTheme(
    mode: ThemeMode,
    tint: LightTint,
    content: @Composable () -> Unit,
) {
    val dark = isAppInDarkTheme(mode)
    val colors = when {
        dark -> DarkGray
        tint == LightTint.BLUE -> LightBlue
        else -> LightGreen
    }
    MaterialTheme(colorScheme = colors, shapes = AppShapes, content = content)
}

/** Color for overdue dates; readable in both themes. */
val OverdueLight = Color(0xFFB3261E)
val OverdueDark = Color(0xFFEF9A9A)
