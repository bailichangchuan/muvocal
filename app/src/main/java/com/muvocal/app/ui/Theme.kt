package com.muvocal.app.ui

import android.app.Activity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.muvocal.app.data.AppearanceRuntime

val HyperBlue = Color(0xFF3482FF)
val XiaomiOrange = Color(0xFFFF6900)

val THEME_COLOR_PRESETS: List<Triple<String, String, Color?>> = listOf(
    Triple("cover", "封面取色", null),
    Triple("blue", "经典蓝", HyperBlue),
    Triple("purple", "星云紫", HyperPurple),
    Triple("orange", "活力橙", XiaomiOrange),
    Triple("green", "翡翠绿", HyperGreen),
    Triple("pink", "蔷薇粉", HyperPink),
    Triple("teal", "青碧色", HyperTeal),
)

/** 桌面图标背景色预设：null 表示跟随主题色 */
val ICON_BACKGROUND_PRESETS: List<Triple<String, String, Color?>> = listOf(
    Triple("theme", "跟随主题", null),
    Triple("blue", "经典蓝", HyperBlue),
    Triple("purple", "星云紫", HyperPurple),
    Triple("orange", "活力橙", XiaomiOrange),
    Triple("green", "翡翠绿", HyperGreen),
    Triple("pink", "蔷薇粉", HyperPink),
    Triple("teal", "青碧色", HyperTeal),
    Triple("dark", "深空黑", Color(0xFF16181D)),
)

fun accentPresetColor(mode: String): Color? = when (mode) {
    "blue" -> HyperBlue
    "purple" -> HyperPurple
    "orange" -> XiaomiOrange
    "green" -> HyperGreen
    "pink" -> HyperPink
    "teal" -> HyperTeal
    else -> null
}

/**
 * 由主题基色派生 Material 配色：容器色与同色系文字色跟随封面/预设色联动。
 */
fun applyAccentToScheme(base: ColorScheme, darkTheme: Boolean, accent: Color): ColorScheme {
    val hsv = colorToHsv(accent)
    val h = hsv[0]
    val s = hsv[1]
    val v = hsv[2]
    val primary: Color
    if (s < 0.16f) {
        primary = accent
    } else if (darkTheme) {
        primary = hsvToColor(h, (s * 0.96f).coerceIn(0.45f, 0.90f), v.coerceIn(0.78f, 0.92f))
    } else {
        primary = hsvToColor(h, s.coerceIn(0.48f, 0.95f), v.coerceIn(0.56f, 0.76f))
    }
    val primaryContainer = if (darkTheme) {
        hsvToColor(h, (s * 0.52f).coerceIn(0.22f, 0.56f), 0.32f)
    } else {
        hsvToColor(h, (s * 0.42f).coerceIn(0.12f, 0.44f), 0.965f)
    }
    val onPrimaryContainer = if (darkTheme) {
        hsvToColor(h, (s * 0.72f).coerceIn(0.30f, 0.68f), 0.97f)
    } else {
        hsvToColor(h, (s * 1.05f).coerceIn(0.58f, 0.95f), 0.50f)
    }
    val luminance = 0.299f * primary.red + 0.587f * primary.green + 0.114f * primary.blue
    val onPrimary = if (luminance > 0.66f) Color(0xFF15171B) else Color.White
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
    )
}

private val HyperOsLightColors = lightColorScheme(
    primary = HyperBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEAF2FF),
    onPrimaryContainer = Color(0xFF175CD3),
    secondary = Color(0xFF5F6B7A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0F2F5),
    onSecondaryContainer = Color(0xFF1C1E21),
    tertiary = XiaomiOrange,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEEE2),
    onTertiaryContainer = Color(0xFF9A3B00),
    background = Color(0xFFF3F4F6),
    onBackground = Color(0xFF1C1E21),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1E21),
    surfaceVariant = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF8A8F99),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FA),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFF3F4F6),
    outline = Color(0xFFD3D7DF),
    outlineVariant = Color(0x0D000000),
    error = Color(0xFFE5484D),
    onError = Color.White,
    errorContainer = Color(0xFFFFF0F0),
    onErrorContainer = Color(0xFF8C1D18),
)

private val HyperOsDarkColors = darkColorScheme(
    primary = HyperBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1B2D4D),
    onPrimaryContainer = Color(0xFF9CC4FF),
    secondary = Color(0xFF9AA3B2),
    onSecondary = Color(0xFF111315),
    secondaryContainer = Color(0xFF262A32),
    onSecondaryContainer = Color(0xFFF2F3F5),
    tertiary = XiaomiOrange,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF3A2414),
    onTertiaryContainer = Color(0xFFFFB27A),
    background = Color(0xFF111315),
    onBackground = Color(0xFFF2F3F5),
    surface = Color(0xFF1C1F24),
    onSurface = Color(0xFFF2F3F5),
    surfaceVariant = Color(0xFF24282F),
    onSurfaceVariant = Color(0xFF8A8F99),
    surfaceContainerLowest = Color(0xFF16181C),
    surfaceContainerLow = Color(0xFF1C1F24),
    surfaceContainer = Color(0xFF1C1F24),
    surfaceContainerHigh = Color(0xFF1C1F24),
    surfaceContainerHighest = Color(0xFF24282F),
    outline = Color(0xFF323740),
    outlineVariant = Color(0x14FFFFFF),
    error = Color(0xFFFF6B70),
    onError = Color(0xFF2A090B),
    errorContainer = Color(0xFF3A191C),
    onErrorContainer = Color(0xFFFFD4D6),
)

/** 墨水屏浅色高对比方案：纯白底 + 纯黑前景/描边，不使用任何彩色强调色 */
private val EinkLightColors = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E0E0),
    onPrimaryContainer = Color.Black,
    secondary = Color(0xFF222222),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E8E8),
    onSecondaryContainer = Color.Black,
    tertiary = Color.Black,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0E0E0),
    onTertiaryContainer = Color.Black,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = Color(0xFF262626),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFF0F0F0),
    outline = Color.Black,
    outlineVariant = Color.Black,
    error = Color.Black,
    onError = Color.White,
    errorContainer = Color(0xFFE0E0E0),
    onErrorContainer = Color.Black,
)

/** 墨水屏深色高对比方案：纯黑底 + 纯白前景/描边 */
private val EinkDarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF333333),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFE0E0E0),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color.White,
    tertiary = Color.White,
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF333333),
    onTertiaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFFDADADA),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color.Black,
    surfaceContainerHighest = Color(0xFF1A1A1A),
    outline = Color.White,
    outlineVariant = Color.White,
    error = Color.White,
    onError = Color.Black,
    errorContainer = Color(0xFF333333),
    onErrorContainer = Color.White,
)

@Composable
fun MuVocalTheme(
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val revision by AppearanceRuntime.revision.collectAsState()
    val currentSong by rememberCurrentSong()

    val darkModeMode = AppearanceRuntime.darkModeMode
    val einkMode = AppearanceRuntime.einkModeEnabled
    val themeColorMode = AppearanceRuntime.themeColorMode
    val resolvedDark = darkTheme ?: resolveDarkTheme(darkModeMode, isSystemInDarkTheme())

    val coverUrl = currentSong?.coverUrl
    var coverAccent by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(coverUrl, themeColorMode, einkMode) {
        // 墨水屏模式不做封面取色，避免无意义的解码与彩色强调色
        if (einkMode || themeColorMode != "cover" || coverUrl.isNullOrBlank()) {
            coverAccent = null
        } else {
            coverAccent = CoverColorExtractor.extract(context, coverUrl)
        }
    }
    @Suppress("UNUSED_VARIABLE")
    val keepRevisionObserved = revision

    val accent = when (themeColorMode) {
        "cover" -> coverAccent ?: HyperBlue
        else -> accentPresetColor(themeColorMode) ?: HyperBlue
    }

    val colorScheme = remember(resolvedDark, accent, einkMode) {
        if (einkMode) {
            if (resolvedDark) EinkDarkColors else EinkLightColors
        } else {
            applyAccentToScheme(
                base = if (resolvedDark) HyperOsDarkColors else HyperOsLightColors,
                darkTheme = resolvedDark,
                accent = accent,
            )
        }
    }

    val view = LocalView.current
    val forceLightBars = forceLightSystemBars
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            // 屏保等强制深色界面使用浅色状态栏/小白条图标，其余情况跟随深浅色主题
            val lightIcons = resolvedDark || forceLightBars
            controller.isAppearanceLightStatusBars = !lightIcons
            controller.isAppearanceLightNavigationBars = !lightIcons
        }
    }

    val defaultIndication = LocalIndication.current
    CompositionLocalProvider(
        LocalEinkMode provides einkMode,
        LocalIndication provides if (einkMode) NoIndication else defaultIndication,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
