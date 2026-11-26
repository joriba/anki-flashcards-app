package app.flashcards.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class ThemeMode {
  Light,
  Dark,
  System,
}

val LocalFlashColors = staticCompositionLocalOf { LightFlashColors }

/** Shorthand for the current theme: `Flash.colors.ink`. */
object Flash {
  val colors: FlashColors
    @Composable @ReadOnlyComposable get() = LocalFlashColors.current
}

@Composable
fun FlashTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
  val dark =
    when (mode) {
      ThemeMode.Light -> false
      ThemeMode.Dark -> true
      ThemeMode.System -> isSystemInDarkTheme()
    }
  val c = if (dark) DarkFlashColors else LightFlashColors

  // Material is only used for Text, text fields and touch feedback; map its scheme onto ours
  // so nothing falls back to Material's purple defaults.
  val scheme =
    if (dark) {
      darkColorScheme(
        primary = c.ink, onPrimary = c.bg, background = c.bg, onBackground = c.ink,
        surface = c.bg, onSurface = c.ink, onSurfaceVariant = c.muted, outline = c.line,
        error = c.again,
      )
    } else {
      lightColorScheme(
        primary = c.ink, onPrimary = c.bg, background = c.bg, onBackground = c.ink,
        surface = c.bg, onSurface = c.ink, onSurfaceVariant = c.muted, outline = c.line,
        error = c.again,
      )
    }

  MaterialTheme(colorScheme = scheme) {
    CompositionLocalProvider(
      LocalFlashColors provides c,
      LocalContentColor provides c.ink,
      LocalTextStyle provides FlashType.Body,
      content = content,
    )
  }
}
