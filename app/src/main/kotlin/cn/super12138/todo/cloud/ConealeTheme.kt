package cn.super12138.todo.cloud

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val colors = darkColorScheme(
    primary = Color(0xFF087FF5), onPrimary = Color.White,
    primaryContainer = Color(0xFF14345C), onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFFB5B5B5), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF303030), onSecondaryContainer = Color.White,
    background = Color.Black, onBackground = Color(0xFFF4F4F4),
    surface = Color(0xFF171717), onSurface = Color(0xFFF4F4F4),
    surfaceVariant = Color(0xFF282828), onSurfaceVariant = Color(0xFFB4B4B4),
    surfaceContainer = Color(0xFF202020), surfaceContainerHigh = Color(0xFF262626),
    surfaceContainerHighest = Color(0xFF303030), outline = Color(0xFF626262),
    outlineVariant = Color(0xFF333333), error = Color(0xFFFFA4A4)
)
@Composable internal fun ConealeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = Shapes(
        extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(20.dp)
    ), content = content)
}
@Composable internal fun PairingStep(number: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Text(number, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        }
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
