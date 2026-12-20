package com.example.pizzeriaapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Claro = lightColorScheme(
    primary = Tomate,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF9E0D4),
    onPrimaryContainer = TomateOscuro,
    secondary = Color(0xFF3F6549),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EBDD),
    onSecondaryContainer = Color(0xFF294A34),
    tertiary = Color(0xFF73501C),
    tertiaryContainer = Color(0xFFF6E7C6),
    onTertiaryContainer = Color(0xFF513608),
    background = Masa,
    onBackground = Tinta,
    surface = Papel,
    onSurface = Tinta,
    surfaceVariant = Color(0xFFF2E9E0),
    onSurfaceVariant = Color(0xFF605047),
    outline = Color(0xFF907F74),
    outlineVariant = Color(0xFFE5D8CC),
    surfaceContainerLow = Papel,
    surfaceContainer = Color(0xFFF6ECE1)
)

private val Oscuro = darkColorScheme(
    primary = Color(0xFFFFB59F),
    onPrimary = Color(0xFF5B2112),
    primaryContainer = Color(0xFF6D3020),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFFAED5B2),
    secondaryContainer = Color(0xFF2C4934),
    onSecondaryContainer = Color(0xFFD4EAD4),
    tertiaryContainer = Color(0xFF513B18),
    onTertiaryContainer = Color(0xFFFFE5AD),
    background = Color(0xFF211916),
    onBackground = Color(0xFFF2E5DB),
    surface = Color(0xFF2C221E),
    onSurface = Color(0xFFF2E5DB),
    surfaceVariant = Color(0xFF473832),
    onSurfaceVariant = Color(0xFFD9C3B7),
    outline = Color(0xFFA68F81),
    outlineVariant = Color(0xFF56443A),
    surfaceContainerLow = Color(0xFF2C221E),
    surfaceContainer = Color(0xFF362923)
)

@Composable
fun PizzeriaAppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) Oscuro else Claro,
        typography = Typography,
        content = content
    )
}
