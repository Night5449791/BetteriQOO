package com.betteriqoo.manager

import android.content.Context
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

internal enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

internal data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val monet: Boolean = false,
    val keyColor: Int = 0,
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TonalSpot,
    val colorSpec: ThemeColorSpec = ThemeColorSpec.Spec2021,
    val pureBlack: Boolean = false,
    val defaultExecMode: ExecMode = ExecMode.AUTO,
)

internal object AppSettingsStore {
    private const val PREFS_NAME = "betteriqoo_settings"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_MONET = "monet"
    private const val KEY_KEY_COLOR = "key_color"
    private const val KEY_PALETTE_STYLE = "palette_style"
    private const val KEY_COLOR_SPEC = "color_spec"
    private const val KEY_PURE_BLACK = "pure_black"
    private const val KEY_EXEC_MODE = "default_exec_mode"

    fun load(context: Context): AppSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val theme = runCatching {
            ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.ordinal)) {
                ThemeMode.SYSTEM
            }
        }.getOrDefault(ThemeMode.SYSTEM)
        val palette = runCatching {
            ThemePaletteStyle.valueOf(
                prefs.getString(KEY_PALETTE_STYLE, ThemePaletteStyle.TonalSpot.name)
                    ?: ThemePaletteStyle.TonalSpot.name,
            )
        }.getOrDefault(ThemePaletteStyle.TonalSpot)
        val spec = runCatching {
            ThemeColorSpec.valueOf(
                prefs.getString(KEY_COLOR_SPEC, ThemeColorSpec.Spec2021.name)
                    ?: ThemeColorSpec.Spec2021.name,
            )
        }.getOrDefault(ThemeColorSpec.Spec2021)
        val exec = runCatching {
            ExecMode.entries.getOrElse(prefs.getInt(KEY_EXEC_MODE, ExecMode.AUTO.ordinal)) {
                ExecMode.AUTO
            }
        }.getOrDefault(ExecMode.AUTO)
        return AppSettings(
            themeMode = theme,
            monet = prefs.getBoolean(KEY_MONET, false),
            keyColor = prefs.getInt(KEY_KEY_COLOR, 0),
            paletteStyle = palette,
            colorSpec = spec,
            pureBlack = prefs.getBoolean(KEY_PURE_BLACK, false),
            defaultExecMode = exec,
        )
    }

    fun save(context: Context, settings: AppSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME_MODE, settings.themeMode.ordinal)
            .putBoolean(KEY_MONET, settings.monet)
            .putInt(KEY_KEY_COLOR, settings.keyColor)
            .putString(KEY_PALETTE_STYLE, settings.paletteStyle.name)
            .putString(KEY_COLOR_SPEC, settings.colorSpec.name)
            .putBoolean(KEY_PURE_BLACK, settings.pureBlack)
            .putInt(KEY_EXEC_MODE, settings.defaultExecMode.ordinal)
            .apply()
    }
}
