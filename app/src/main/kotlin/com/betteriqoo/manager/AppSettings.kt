package com.betteriqoo.manager

import android.content.Context

internal enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

internal data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pureBlack: Boolean = false,
    val defaultExecMode: ExecMode = ExecMode.AUTO,
)

internal object AppSettingsStore {
    private const val PREFS_NAME = "betteriqoo_settings"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_PURE_BLACK = "pure_black"
    private const val KEY_EXEC_MODE = "default_exec_mode"

    fun load(context: Context): AppSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val theme = runCatching {
            ThemeMode.entries.getOrElse(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.ordinal)) {
                ThemeMode.SYSTEM
            }
        }.getOrDefault(ThemeMode.SYSTEM)
        val exec = runCatching {
            ExecMode.entries.getOrElse(prefs.getInt(KEY_EXEC_MODE, ExecMode.AUTO.ordinal)) {
                ExecMode.AUTO
            }
        }.getOrDefault(ExecMode.AUTO)
        return AppSettings(
            themeMode = theme,
            pureBlack = prefs.getBoolean(KEY_PURE_BLACK, false),
            defaultExecMode = exec,
        )
    }

    fun save(context: Context, settings: AppSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME_MODE, settings.themeMode.ordinal)
            .putBoolean(KEY_PURE_BLACK, settings.pureBlack)
            .putInt(KEY_EXEC_MODE, settings.defaultExecMode.ordinal)
            .apply()
    }
}
