package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.graphics.Color

private val DarkColorScheme =
  darkColorScheme(
    primary = PrimaryIndigoLight,
    secondary = BorderSlate50,
    tertiary = ErrorRed500,
    background = TextSlate900,
    surface = TextSlate800,
    onPrimary = PrimaryIndigoDark,
    onSecondary = TextSlate900,
    onTertiary = TextSlate900,
    onBackground = BackgroundLight,
    onSurface = BackgroundLight,
    surfaceVariant = TextSlate700,
    onSurfaceVariant = TextSlate400
  )

private val LightColorScheme =
  lightColorScheme(
    primary = PrimaryIndigo,
    secondary = BorderSlate100,
    tertiary = ErrorRed600,
    background = BackgroundLight,
    surface = SurfaceWhite,
    onPrimary = Color.White,
    onSecondary = TextSlate800,
    onTertiary = Color.White,
    onBackground = TextSlate900,
    onSurface = TextSlate800,
    surfaceVariant = BorderSlate50,
    onSurfaceVariant = TextSlate500,
    outlineVariant = BorderSlate100,
    error = ErrorRed600,
    errorContainer = ErrorRed50,
    onErrorContainer = ErrorRed500
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Dynamic color is available on Android 12+
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
