package au.cardprice.scanner.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Style C, "Market Terminal": black, green accent, mono numbers, square corners. */
object C {
    val Bg = Color(0xFF0B0B0B)
    val Surface = Color(0xFF141414)
    val Border = Color(0xFF2B2B2B)
    val Text = Color(0xFFEDEDED)
    val Muted = Color(0xFF9A9A9A)
    val Accent = Color(0xFF3DDC97)
    val OnAccent = Color(0xFF0B0B0B)
    val Down = Color(0xFFFF8A3D)
    val Camera = Color(0xFF05070A)
}

val Mono = FontFamily.Monospace
val Sq = RoundedCornerShape(4.dp)
val Sq6 = RoundedCornerShape(6.dp)
val RoundedSmall = RoundedCornerShape(3.dp)

fun money(v: Double): String = String.format(Locale.US, "$%,.2f", v)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Accent, onPrimary = C.OnAccent,
            background = C.Bg, onBackground = C.Text,
            surface = C.Surface, onSurface = C.Text,
            error = C.Down,
        ),
        content = content,
    )
}
