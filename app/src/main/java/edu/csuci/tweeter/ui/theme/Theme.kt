package edu.csuci.tweeter.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import edu.csuci.tweeter.data.ThemeRepository

/** Whether the app is dark now: following the user's theme choice (Light or Dark). */
@Composable
fun isDarkTheme(repository: ThemeRepository): Boolean {
    val choice by repository.themeChoice.collectAsState()
    return choice == ThemeChoice.DARK
}

/**
 * Theme of the app, taken from the designs: black and white with gray text, one red accent, and
 * the Manrope typeface.
 *
 * The dark color scheme mirrors the light one; the designs only show light screens, so its colors
 * are our own.
 *
 * @param darkTheme Whether to use the dark colors.
 * @param content The UI to theme.
 */
@Composable
fun TweeterTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalVoteColors provides if (darkTheme) DARK_VOTE_COLORS else LIGHT_VOTE_COLORS
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) darkColors else lightColors,
            typography = TYPOGRAPHY,
            content = content
        )
    }
}

/**
 * The colors of the animal name a post shows, by whether every vote on the post agrees with it,
 * which no Material color role stands for.
 *
 * @property agreed The name every vote agrees with.
 * @property disputed The name some votes disagree with.
 */
@Immutable
data class VoteColors(val agreed: Color, val disputed: Color)

/** The current theme's [VoteColors], which [TweeterTheme] provides. */
val LocalVoteColors = staticCompositionLocalOf { LIGHT_VOTE_COLORS }

private val LIGHT_VOTE_COLORS = VoteColors(agreed = AGREED_GREEN, disputed = DISPUTED_YELLOW)

private val DARK_VOTE_COLORS =
    VoteColors(agreed = DARK_AGREED_GREEN, disputed = DARK_DISPUTED_YELLOW)

// Roles the designs don't show use the same neutral grays, so Material's default purple never
// appears.
private val lightColors = lightColorScheme(
    primary = BLUE,
    onPrimary = WHITE,
    primaryContainer = LIGHT_GRAY,
    onPrimaryContainer = BLUE,
    inversePrimary = WHITE,
    secondary = MUTED_TEXT,
    onSecondary = WHITE,
    secondaryContainer = PALE_GRAY,
    onSecondaryContainer = BLUE,
    tertiary = ACCENT_RED,
    onTertiary = WHITE,
    tertiaryContainer = PALE_GRAY,
    onTertiaryContainer = BLUE,
    background = WHITE,
    onBackground = BLUE,
    surface = WHITE,
    onSurface = BLUE,
    surfaceVariant = LIGHT_GRAY,
    onSurfaceVariant = MUTED_TEXT,
    // No tint on raised surfaces; the designs are flat white.
    surfaceTint = WHITE,
    inverseSurface = BLUE,
    inverseOnSurface = WHITE,
    error = ERROR_RED,
    onError = WHITE,
    errorContainer = PALE_GRAY,
    onErrorContainer = ERROR_RED,
    outline = MID_GRAY,
    outlineVariant = DIVIDER_GRAY,
    surfaceBright = WHITE,
    surfaceDim = LIGHT_GRAY,
    surfaceContainerLowest = WHITE,
    surfaceContainerLow = WHITE,
    surfaceContainer = WHITE,
    surfaceContainerHigh = PALE_GRAY,
    surfaceContainerHighest = LIGHT_GRAY
)

private val darkColors = darkColorScheme(
    primary = DARK_TEXT,
    onPrimary = INK,
    primaryContainer = DARK_LIGHT_GRAY,
    onPrimaryContainer = DARK_TEXT,
    inversePrimary = INK,
    secondary = DARK_MUTED_TEXT,
    onSecondary = INK,
    secondaryContainer = DARK_PALE_GRAY,
    onSecondaryContainer = DARK_TEXT,
    tertiary = ACCENT_RED,
    onTertiary = WHITE,
    tertiaryContainer = DARK_PALE_GRAY,
    onTertiaryContainer = DARK_TEXT,
    background = DARK_SURFACE,
    onBackground = DARK_TEXT,
    surface = DARK_SURFACE,
    onSurface = DARK_TEXT,
    surfaceVariant = DARK_LIGHT_GRAY,
    onSurfaceVariant = DARK_MUTED_TEXT,
    // No tint on raised surfaces, same as the light scheme.
    surfaceTint = DARK_SURFACE,
    inverseSurface = DARK_TEXT,
    inverseOnSurface = INK,
    error = DARK_ERROR_RED,
    onError = INK,
    errorContainer = DARK_PALE_GRAY,
    onErrorContainer = DARK_ERROR_RED,
    outline = MID_GRAY,
    outlineVariant = DARK_DIVIDER_GRAY,
    surfaceBright = DARK_LIGHT_GRAY,
    surfaceDim = DARK_SURFACE,
    surfaceContainerLowest = DARK_SURFACE,
    surfaceContainerLow = DARK_SURFACE,
    surfaceContainer = DARK_SURFACE,
    surfaceContainerHigh = DARK_PALE_GRAY,
    surfaceContainerHighest = DARK_LIGHT_GRAY
)
