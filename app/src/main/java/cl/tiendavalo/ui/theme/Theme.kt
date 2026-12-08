package cl.tiendavalo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Fondo = Color(0xFF0F1923)
val Tarjeta = Color(0xFF1B2733)
val Rojo = Color(0xFFFF4655)
val Crema = Color(0xFFECE8E1)
val Gris = Color(0xFF8B978F)

private val colors = darkColorScheme(
    primary = Rojo,
    onPrimary = Color.White,
    background = Fondo,
    onBackground = Crema,
    surface = Tarjeta,
    onSurface = Crema,
    surfaceVariant = Tarjeta,
    onSurfaceVariant = Gris,
    error = Rojo,
)

@Composable
fun TiendaValoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
