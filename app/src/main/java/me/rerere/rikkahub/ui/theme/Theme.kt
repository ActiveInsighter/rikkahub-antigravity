package me.rerere.rikkahub.ui.theme

import android.os.Build
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.serialization.Serializable
import me.rerere.rikkahub.ui.hooks.rememberAmoledDarkMode
import me.rerere.rikkahub.ui.hooks.rememberCurrentColorMode
import me.rerere.rikkahub.ui.hooks.rememberUserSettingsState
import me.rerere.rikkahub.utils.getActivity

private val ExtendLightColors = lightExtendColors()
private val ExtendDarkColors = darkExtendColors()
val LocalExtendColors = compositionLocalOf { ExtendLightColors }

val LocalDarkMode = compositionLocalOf { false }

private val AMOLED_DARK_BACKGROUND = Color(0xFF000000)

// 浅色模式基础表面与背景 Token
private val LIGHT_TEXT_DENSE_BACKGROUND = Color(0xFFF9FAF7)      // AI 聊天、文档等文字密集页面
private val LIGHT_SYSTEM_PAGE_BACKGROUND = Color(0xFFF0EFEB)     // 设置等系统页面、代码块顶部栏
private val LIGHT_SIDEBAR_CODE_BACKGROUND = Color(0xFFF3F4EF)    // 侧边栏、代码块正文、展开弹窗
private val LIGHT_SETTING_ITEM_BACKGROUND = Color(0xFFFFFFFF)    // 设置列表按钮纯白
private val LIGHT_SURFACE_CONTAINER_HIGH = Color(0xFFEAE9E4)
private val LIGHT_SURFACE_CONTAINER_HIGHEST = Color(0xFFE3E2DD)
private val LIGHT_SURFACE_VARIANT = Color(0xFFEAE9E4)
private val LIGHT_SURFACE_DIM = Color(0xFFE4E3DE)
private val LIGHT_OUTLINE_VARIANT = Color(0xFFDFDED9)

@Serializable
enum class ColorMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Composable
fun RikkahubTheme(
    colorMode: ColorMode = rememberCurrentColorMode(),
    content: @Composable () -> Unit
) {
    val settings by rememberUserSettingsState()

    val darkTheme = when (colorMode) {
        ColorMode.SYSTEM -> isSystemInDarkTheme()
        ColorMode.LIGHT -> false
        ColorMode.DARK -> true
    }
    val amoledDarkMode by rememberAmoledDarkMode()

    val colorScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> {
            val theme = findThemeById(settings.themeId, settings.customThemes)
                ?: findPresetTheme(settings.themeId)
            theme.getColorScheme(dark = darkTheme)
        }
    }
    val colorSchemeConverted = remember(darkTheme, amoledDarkMode, colorScheme) {
        when {
            darkTheme && amoledDarkMode -> {
                colorScheme.copy(
                    background = AMOLED_DARK_BACKGROUND,
                    surface = AMOLED_DARK_BACKGROUND,
                )
            }
            !darkTheme -> {
                colorScheme.copy(
                    background = LIGHT_TEXT_DENSE_BACKGROUND,
                    surface = LIGHT_TEXT_DENSE_BACKGROUND,
                    surfaceBright = LIGHT_SETTING_ITEM_BACKGROUND,
                    surfaceDim = LIGHT_SURFACE_DIM,
                    surfaceVariant = LIGHT_SURFACE_VARIANT,
                    outlineVariant = LIGHT_OUTLINE_VARIANT,
                    surfaceContainerLowest = LIGHT_SETTING_ITEM_BACKGROUND,
                    surfaceContainerLow = LIGHT_SIDEBAR_CODE_BACKGROUND,
                    surfaceContainer = LIGHT_SYSTEM_PAGE_BACKGROUND,
                    surfaceContainerHigh = LIGHT_SURFACE_CONTAINER_HIGH,
                    surfaceContainerHighest = LIGHT_SURFACE_CONTAINER_HIGHEST,
                )
            }
            else -> colorScheme
        }
    }
    val extendColors = if (darkTheme) ExtendDarkColors else ExtendLightColors

    // 更新状态栏图标颜色
    val view = LocalView.current
    val activity = view.context.getActivity()
    // 浮窗可能使用 Application Context，没有可更新系统栏的 Activity。
    if (!view.isInEditMode && activity != null) {
        DisposableEffect(view, activity, darkTheme) {
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, view)
            val previousLightStatusBars = controller.isAppearanceLightStatusBars
            val previousLightNavigationBars = controller.isAppearanceLightNavigationBars
            controller.apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
            onDispose {
                // 嵌套主题（如终端的深色主题）退出时恢复原有系统栏图标颜色。
                controller.isAppearanceLightStatusBars = previousLightStatusBars
                controller.isAppearanceLightNavigationBars = previousLightNavigationBars
            }
        }
    }

    CompositionLocalProvider(
        LocalDarkMode provides darkTheme,
        LocalExtendColors provides extendColors,
        LocalOverscrollFactory provides null,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorSchemeConverted,
            typography = Typography,
            content = content,
            motionScheme = MotionScheme.expressive()
        )
    }
}

val MaterialTheme.extendColors
    @Composable
    @ReadOnlyComposable
    get() = LocalExtendColors.current
