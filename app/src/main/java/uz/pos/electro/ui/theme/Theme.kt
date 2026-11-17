package uz.pos.electro.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * Line kassa — telefon maketi (2026-11) ranglari.
 * Maket: https://claude.ai/artifact/UMZN55UVrU8HoScxxTdhDq  (CSS: .lk / .lk.dark)
 * Yangi ekranlar MaterialTheme.lk.* tokenlaridan foydalanadi; eski ekranlar
 * Material colorScheme orqali shu ranglarni avtomatik oladi.
 */
@Immutable
data class LkColors(
    val bg: Color,
    val surface: Color,
    val soft: Color,
    val line: Color,
    val strong: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    /** Tugma foni (oq matn bilan). */
    val accent: Color,
    /** Matn/ikonka uchun aksent (qorong'ida yorqinroq). */
    val accentInk: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val ok: Color,
    val okSolid: Color,
    val okSoft: Color,
    val okLine: Color,
    val warn: Color,
    val warnSoft: Color,
    val bad: Color,
    val badSoft: Color,
    val badLine: Color,
    val scrim: Color,
    val hero: Color,
    val heroSub: Color,
    val isDark: Boolean
)

val LkLight = LkColors(
    bg = Color(0xFFF2F4F6), surface = Color(0xFFFFFFFF), soft = Color(0xFFEEF1F3),
    line = Color(0xFFE1E6EA), strong = Color(0xFFC9D2D8),
    ink = Color(0xFF0F1B21), ink2 = Color(0xFF4F5F68), ink3 = Color(0xFF64737C),
    accent = Color(0xFF0B6477), accentInk = Color(0xFF0B6477), accentSoft = Color(0xFFE3F0F2),
    onAccent = Color.White,
    ok = Color(0xFF157A3B), okSolid = Color(0xFF157A3B), okSoft = Color(0xFFE6F4EB), okLine = Color(0xFFA9D8B9),
    warn = Color(0xFFA04B06), warnSoft = Color(0xFFFDF1E4),
    bad = Color(0xFFC21F1F), badSoft = Color(0xFFFDEDED), badLine = Color(0xFFF3BDBD),
    scrim = Color(0x800F1B21), hero = Color(0xFF0B6477), heroSub = Color(0xFFCDE8EE),
    isDark = false
)

val LkDark = LkColors(
    bg = Color(0xFF0B1215), surface = Color(0xFF121B1F), soft = Color(0xFF1C282E),
    line = Color(0xFF24323A), strong = Color(0xFF34454E),
    ink = Color(0xFFE7EEF1), ink2 = Color(0xFFA1B1BA), ink3 = Color(0xFF8A9BA4),
    accent = Color(0xFF0E7A8F), accentInk = Color(0xFF5CC4D6), accentSoft = Color(0xFF11313A),
    onAccent = Color.White,
    ok = Color(0xFF5BD38A), okSolid = Color(0xFF157A3B), okSoft = Color(0xFF12291C), okLine = Color(0xFF1F4D31),
    warn = Color(0xFFF2B35A), warnSoft = Color(0xFF2B2112),
    bad = Color(0xFFF07070), badSoft = Color(0xFF2E1515), badLine = Color(0xFF5A2626),
    scrim = Color(0x99000000), hero = Color(0xFF11313A), heroSub = Color(0xFFA1B1BA),
    isDark = true
)

val LocalLk = staticCompositionLocalOf { LkLight }

/** Maket tokenlari: `MaterialTheme.lk.accent`, `MaterialTheme.lk.ink2` ... */
val MaterialTheme.lk: LkColors
    @Composable @ReadOnlyComposable get() = LocalLk.current

// ---- Eski nomlar (ko'p ekranlarda ishlatiladi) — yangi maket ranglariga bog'langan ----
val LinePrimary = Color(0xFF0B6477)
val LineOnPrimary = Color(0xFFFFFFFF)
val LinePrimaryContainer = LkLight.accentSoft
val LineOnPrimaryContainer = Color(0xFF06404C)

val LineSecondary = LkLight.ok
val LineOnSecondary = Color(0xFFFFFFFF)
val LineSecondaryContainer = LkLight.okSoft
val LineOnSecondaryContainer = Color(0xFF0E4F27)

val LineBackground = LkLight.bg
val LineSurface = LkLight.surface
val LineSurfaceVariant = LkLight.soft
val LineOnSurface = LkLight.ink
val LineOnSurfaceVariant = LkLight.ink3
val LineOutline = LkLight.strong
val LineError = LkLight.bad
val LineErrorContainer = LkLight.badSoft

val LineDarkBackground = LkDark.bg
val LineDarkSurface = LkDark.surface
val LineDarkSurfaceVariant = LkDark.soft
val LineDarkOnSurface = LkDark.ink
val LineDarkOnSurfaceVariant = LkDark.ink2
val LineDarkPrimaryContainer = LkDark.accentSoft
val LineDarkOnPrimaryContainer = Color(0xFFCDE8EE)
val LineDarkOutline = LkDark.strong

// Shakllar: maketdagi 10–16 dp burchaklar
val AppleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val AppleTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp)
)

private fun schemeFor(c: LkColors) = if (c.isDark) darkColorScheme(
    // Qorong'ida eski ekranlar primary'ni matn sifatida ham ishlatadi → yorqin aksent
    primary = c.accentInk, onPrimary = Color(0xFF062A31),
    primaryContainer = c.accentSoft, onPrimaryContainer = Color(0xFFCDE8EE),
    secondary = c.ok, onSecondary = Color(0xFF06210F),
    secondaryContainer = c.okSoft, onSecondaryContainer = c.ok,
    tertiary = c.warn, onTertiary = Color(0xFF2B2112),
    background = c.bg, onBackground = c.ink,
    surface = c.surface, onSurface = c.ink,
    surfaceVariant = c.soft, onSurfaceVariant = c.ink2,
    surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
    surfaceContainerHigh = c.soft, surfaceContainerHighest = c.soft,
    outline = c.strong, outlineVariant = c.line,
    error = c.bad, onError = Color(0xFF2E1515), errorContainer = c.badSoft, onErrorContainer = c.bad,
    scrim = Color.Black
) else lightColorScheme(
    primary = c.accent, onPrimary = c.onAccent,
    primaryContainer = c.accentSoft, onPrimaryContainer = LineOnPrimaryContainer,
    secondary = c.ok, onSecondary = Color.White,
    secondaryContainer = c.okSoft, onSecondaryContainer = LineOnSecondaryContainer,
    tertiary = c.warn, onTertiary = Color.White,
    background = c.bg, onBackground = c.ink,
    surface = c.surface, onSurface = c.ink,
    surfaceVariant = c.soft, onSurfaceVariant = c.ink3,
    surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
    surfaceContainerHigh = c.soft, surfaceContainerHighest = c.soft,
    outline = c.strong, outlineVariant = c.line,
    error = c.bad, onError = Color.White, errorContainer = c.badSoft, onErrorContainer = c.bad,
    scrim = c.ink
)

/** Ilova ichidagi mavzu tanlovi (Sozlamalar → Ko'rinish). */
enum class ThemeMode(val label: String) { SYSTEM("Tizim"), LIGHT("Yorug'"), DARK("Qorong'i") }

object ThemeModeStore {
    private const val PREFS = "ui_prefs"
    private const val KEY = "theme_mode"
    private val _mode = MutableStateFlow(ThemeMode.SYSTEM)
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        val saved = appContext!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _mode.value = ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.SYSTEM
    }

    fun set(mode: ThemeMode) {
        _mode.value = mode
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(KEY, mode.name)?.apply()
    }
}

@Composable
fun LinePOSTheme(
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit
) {
    val mode by ThemeModeStore.mode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val dark = darkTheme ?: when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val lk = if (dark) LkDark else LkLight
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = lk.surface.toArgb()
            window.navigationBarColor = lk.surface.toArgb()
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !dark
            insets.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(LocalLk provides lk) {
        MaterialTheme(
            colorScheme = schemeFor(lk),
            shapes = AppleShapes,
            typography = AppleTypography,
            content = content
        )
    }
}
