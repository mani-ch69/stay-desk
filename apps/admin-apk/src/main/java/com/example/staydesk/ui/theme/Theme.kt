package com.example.staydesk.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.staydesk.utils.SecurityManager

private val DarkColorScheme = darkColorScheme(
    primary = SecondaryBlue,
    onPrimary = Color.White,
    secondary = AccentTeal,
    tertiary = AccentTeal,
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF475569)
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    secondary = SecondaryBlue,
    tertiary = AccentTeal,
    background = BackgroundLight,
    surface = SurfaceWhite
)

object StayDeskThemeController {
    var isDarkTheme by mutableStateOf(false)
        private set

    fun init(context: Context) {
        isDarkTheme = SecurityManager(context.applicationContext).isDarkThemeEnabled()
    }

    fun setDarkTheme(context: Context, enabled: Boolean) {
        isDarkTheme = enabled
        SecurityManager(context.applicationContext).setDarkThemeEnabled(enabled)
    }
}

object StayDeskGlass {
    private val isDark: Boolean get() = StayDeskThemeController.isDarkTheme

    val CardColor: Color
        get() = if (isDark) Color(0xFF0F172A).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.62f)
    val HeaderColor: Color
        get() = if (isDark) Color(0xFF0F172A).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.78f)
    val BarColor: Color
        get() = if (isDark) Color(0xFF0F172A).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.88f)
    val BorderColor: Color
        get() = if (isDark) Color(0xFF475569).copy(alpha = 0.60f) else Color.White.copy(alpha = 0.85f)
    val SubtleBorderColor: Color
        get() = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
    val BackdropOverlay: Color
        get() = if (isDark) Color(0xFF020617).copy(alpha = 0.72f) else Color(0xFFF1F5F9).copy(alpha = 0.32f)
    val InnerCardColor: Color
        get() = if (isDark) Color(0xFF1E293B).copy(alpha = 0.90f) else Color(0xFFF8FAFC)
    val InputContainerColor: Color
        get() = if (isDark) Color(0xFF1E293B) else Color.White
    val SurfaceColor: Color
        get() = if (isDark) Color(0xFF1E293B) else Color.White
    val PillSurfaceColor: Color
        get() = if (isDark) Color(0xFF334155).copy(alpha = 0.72f) else Color(0xFFF1F5F9)
    val TextPrimary: Color
        get() = if (isDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val TextSecondary: Color
        get() = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155)
    val TextMuted: Color
        get() = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val CardShape = RoundedCornerShape(16.dp)
    val LargeCardShape = RoundedCornerShape(20.dp)

    @Composable
    fun cardColors() = CardDefaults.cardColors(
        containerColor = CardColor,
        contentColor = TextPrimary
    )

    @Composable
    fun cardElevation() = CardDefaults.cardElevation(defaultElevation = 0.dp)

    fun cardBorder() = BorderStroke(1.dp, BorderColor)
}

@Composable
fun StayDeskTheme(
    darkTheme: Boolean = StayDeskThemeController.isDarkTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = (if (darkTheme) Color(0xFF0F172A) else colorScheme.primary).toArgb()
            window.navigationBarColor = (if (darkTheme) Color(0xFF0F172A) else SurfaceWhite).toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
