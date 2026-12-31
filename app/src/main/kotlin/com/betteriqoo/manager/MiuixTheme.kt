package com.betteriqoo.manager

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/** Resolves the effective dark-mode flag from the user's theme mode and the system setting. */
internal fun AppSettings.resolveDark(systemDark: Boolean): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * Seed color for dynamic (Monet) colors: a custom key color when selected, otherwise the
 * system's Material You accent1 color so the palette follows the wallpaper.
 */
@Composable
internal fun rememberSeedColor(settings: AppSettings): Color? {
    if (!settings.monet) return null
    if (settings.keyColor != 0) return Color(settings.keyColor)
    val context = LocalContext.current
    return remember(context) {
        runCatching { Color(context.getColor(android.R.color.system_accent1_600)) }
            .getOrElse { Color(0xFF3482FF) }
    }
}

@Composable
internal fun rememberThemeController(
    settings: AppSettings,
    dark: Boolean,
    seed: Color?,
): ThemeController = remember(
    settings.themeMode,
    settings.monet,
    settings.keyColor,
    settings.paletteStyle,
    settings.colorSpec,
    dark,
    seed,
) {
    ThemeController(
        colorSchemeMode = if (settings.monet) {
            when (settings.themeMode) {
                ThemeMode.SYSTEM -> ColorSchemeMode.MonetSystem
                ThemeMode.LIGHT -> ColorSchemeMode.MonetLight
                ThemeMode.DARK -> ColorSchemeMode.MonetDark
            }
        } else {
            when (settings.themeMode) {
                ThemeMode.SYSTEM -> ColorSchemeMode.System
                ThemeMode.LIGHT -> ColorSchemeMode.Light
                ThemeMode.DARK -> ColorSchemeMode.Dark
            }
        },
        keyColor = seed,
        isDark = dark,
        paletteStyle = settings.paletteStyle,
        colorSpec = settings.colorSpec,
    )
}

/** Pure black background for AMOLED screens, applied on top of the resolved dark scheme. */
internal fun Colors.withPureBlackBackground(): Colors = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color.Black,
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF101010),
)

/** Backdrop used by the glass top bar / bottom bar; null when blur is off or unsupported. */
@Composable
internal fun rememberBlurBackdrop(enabled: Boolean): LayerBackdrop? {
    if (!enabled || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
}

internal fun ThemePaletteStyle.label(): String = when (this) {
    ThemePaletteStyle.TonalSpot -> "TonalSpot（色调点）"
    ThemePaletteStyle.Neutral -> "Neutral（中性）"
    ThemePaletteStyle.Vibrant -> "Vibrant（鲜艳）"
    ThemePaletteStyle.Expressive -> "Expressive（表现力）"
    ThemePaletteStyle.Rainbow -> "Rainbow（彩虹）"
    ThemePaletteStyle.FruitSalad -> "FruitSalad（水果沙拉）"
    ThemePaletteStyle.Monochrome -> "Monochrome（单色）"
    ThemePaletteStyle.Fidelity -> "Fidelity（保真）"
    ThemePaletteStyle.Content -> "Content（内容）"
    ThemePaletteStyle.Cmf -> "Cmf（色彩管理）"
}

internal fun themeSummary(settings: AppSettings): String = buildString {
    append(settings.themeMode.label)
    if (settings.monet) {
        append(" · 动态取色 · ")
        append(settings.paletteStyle.label())
        if (settings.colorSpec == top.yukonga.miuix.kmp.theme.ThemeColorSpec.Spec2025) {
            append(" · Spec 2025")
        }
    } else {
        append(" · 经典配色")
    }
    if (settings.pureBlack) append(" · 纯黑")
}
