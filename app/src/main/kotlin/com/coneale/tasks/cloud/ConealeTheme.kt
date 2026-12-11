package com.coneale.tasks.cloud

import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Brand colors mapped to Material 3 semantic roles, with accessible contrast in both modes.
private val dark = darkColorScheme(
    primary = Color(0xFFA8C7FF), onPrimary = Color(0xFF003062),
    primaryContainer = Color(0xFF154779), onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFFBFC7DC), onSecondary = Color(0xFF283140),
    secondaryContainer = Color(0xFF384355), onSecondaryContainer = Color(0xFFDEE6FA),
    tertiary = Color(0xFFA6D8C2), onTertiary = Color(0xFF08382A),
    tertiaryContainer = Color(0xFF244F40), onTertiaryContainer = Color(0xFFC3F3DC),
    background = Color.Black, onBackground = Color(0xFFF0F1F5),
    surface = Color(0xFF15171C), onSurface = Color(0xFFF0F1F5),
    surfaceVariant = Color(0xFF414650), onSurfaceVariant = Color(0xFFC2C6D0),
    surfaceContainerLowest = Color(0xFF08090B), surfaceContainerLow = Color(0xFF191B20),
    surfaceContainer = Color(0xFF202229), surfaceContainerHigh = Color(0xFF292C33),
    surfaceContainerHighest = Color(0xFF34373E), outline = Color(0xFF8D929D),
    outlineVariant = Color(0xFF414650), error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6)
)
private val light = lightColorScheme(
    primary = Color(0xFF005DBB), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF), onPrimaryContainer = Color(0xFF001C3B),
    secondary = Color(0xFF505F76), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE7FB), onSecondaryContainer = Color(0xFF182C43),
    tertiary = Color(0xFF316953), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC2F0D8), onTertiaryContainer = Color(0xFF002117),
    background = Color(0xFFF9F9FC), onBackground = Color(0xFF191B21),
    surface = Color(0xFFF9F9FC), onSurface = Color(0xFF191B21),
    surfaceVariant = Color(0xFFE0E3EB), onSurfaceVariant = Color(0xFF424751),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF3F4F8),
    surfaceContainer = Color(0xFFEAEDF3), surfaceContainerHigh = Color(0xFFE4E7EF),
    surfaceContainerHighest = Color(0xFFDEE1EA), outline = Color(0xFF737783),
    outlineVariant = Color(0xFFC3C7D1), error = Color(0xFFBA1A1A),
    onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002)
)
@Composable internal fun ConealeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkMode = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkMode) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (darkMode) dark else light
    MaterialTheme(colorScheme = scheme, shapes = Shapes(
        extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(28.dp)
    ), content = content)
}
@Composable internal fun PairingStep(number: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Text(number, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.labelMedium)
        }
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
