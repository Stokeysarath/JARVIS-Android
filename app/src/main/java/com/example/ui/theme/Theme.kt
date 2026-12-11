package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = JarvisCyan,
    onPrimary = JarvisVoidBlack,
    primaryContainer = JarvisSurfaceElevated,
    onPrimaryContainer = JarvisCyan,
    secondary = JarvisCobalt,
    onSecondary = JarvisIceText,
    secondaryContainer = JarvisSurfaceCard,
    onSecondaryContainer = JarvisIceText,
    tertiary = JarvisEmerald,
    onTertiary = JarvisVoidBlack,
    background = JarvisVoidBlack,
    onBackground = JarvisIceText,
    surface = JarvisDeepNavy,
    onSurface = JarvisIceText,
    surfaceVariant = JarvisSurfaceCard,
    onSurfaceVariant = JarvisMutedText,
    outline = JarvisBorderSubtle,
    error = JarvisCrimson,
    onError = JarvisVoidBlack
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
