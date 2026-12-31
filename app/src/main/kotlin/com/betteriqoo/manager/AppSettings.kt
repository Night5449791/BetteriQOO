package com.betteriqoo.manager

import android.content.Context
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode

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
    val enableBlur: Boolean = true,
    val pageScale: Float = 1f,
    val floatingBottomBar: Boolean = false,
    val navigationBadge: Boolean = true,
    val predictiveBack: Boolean = true,
    val swipeDismiss: Boolean = true,
    val pagerMode: PagerInterceptionMode = PagerInterceptionMode.CrossAxis,
    val hwuiAccel: Boolean = false,
    val highTempBrightness: Boolean = false,
    val gpuFull: Boolean = false,
    val breathMode: BreathMode = BreathMode.OFF,
    val breathColor: Int = 0xFFFFFF,
    val breathLevel: Int = 15,
    val breathImax: Int = 2,
    val breathRiseMs: Int = 770,
    val breathHoldMs: Int = 1040,
    val breathFallMs: Int = 768,
    val breathOffMs: Int = 2496,
    val breathCycle: Int = 0,
    val qboostRunning: Boolean = false,
    val qboostMin: Int = 50,
    val qboostMax: Int = 100,
    val mtkRunning: Boolean = false,
    val mtkFreqSelection: String = "",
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
    private const val KEY_ENABLE_BLUR = "enable_blur"
    private const val KEY_PAGE_SCALE = "page_scale"
    private const val KEY_FLOATING_BOTTOM_BAR = "floating_bottom_bar"
    private const val KEY_NAVIGATION_BADGE = "navigation_badge"
    private const val KEY_PREDICTIVE_BACK = "predictive_back"
    private const val KEY_SWIPE_DISMISS = "swipe_dismiss"
    private const val KEY_PAGER_MODE = "pager_mode"
    private const val KEY_HWUI_ACCEL = "hwui_accel"
    private const val KEY_HIGH_TEMP_BRIGHTNESS = "high_temp_brightness"
    private const val KEY_GPU_FULL = "gpu_full"
    private const val KEY_BREATH_MODE = "breath_mode"
    private const val KEY_BREATH_COLOR = "breath_color"
    private const val KEY_BREATH_LEVEL = "breath_level"
    private const val KEY_BREATH_IMAX = "breath_imax"
    private const val KEY_BREATH_RISE_MS = "breath_rise_ms"
    private const val KEY_BREATH_HOLD_MS = "breath_hold_ms"
    private const val KEY_BREATH_FALL_MS = "breath_fall_ms"
    private const val KEY_BREATH_OFF_MS = "breath_off_ms"
    private const val KEY_BREATH_CYCLE = "breath_cycle"
    private const val KEY_QBOOST_RUNNING = "qboost_running"
    private const val KEY_QBOOST_MIN = "qboost_min"
    private const val KEY_QBOOST_MAX = "qboost_max"
    private const val KEY_MTK_RUNNING = "mtk_running"
    private const val KEY_MTK_FREQ_SELECTION = "mtk_freq_selection"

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
        val pager = runCatching {
            PagerInterceptionMode.valueOf(
                prefs.getString(KEY_PAGER_MODE, PagerInterceptionMode.CrossAxis.name)
                    ?: PagerInterceptionMode.CrossAxis.name,
            )
        }.getOrDefault(PagerInterceptionMode.CrossAxis)
        val qMin = prefs.getInt(KEY_QBOOST_MIN, 50).coerceIn(0, 100)
        val qMax = prefs.getInt(KEY_QBOOST_MAX, 100).coerceIn(qMin, 100)
        return AppSettings(
            themeMode = theme,
            monet = prefs.getBoolean(KEY_MONET, false),
            keyColor = prefs.getInt(KEY_KEY_COLOR, 0),
            paletteStyle = palette,
            colorSpec = spec,
            pureBlack = prefs.getBoolean(KEY_PURE_BLACK, false),
            defaultExecMode = exec,
            enableBlur = prefs.getBoolean(KEY_ENABLE_BLUR, true),
            pageScale = prefs.getFloat(KEY_PAGE_SCALE, 1f).coerceIn(0.8f, 1.1f),
            floatingBottomBar = prefs.getBoolean(KEY_FLOATING_BOTTOM_BAR, false),
            navigationBadge = prefs.getBoolean(KEY_NAVIGATION_BADGE, true),
            predictiveBack = prefs.getBoolean(KEY_PREDICTIVE_BACK, true),
            swipeDismiss = prefs.getBoolean(KEY_SWIPE_DISMISS, true),
            pagerMode = pager,
            hwuiAccel = prefs.getBoolean(KEY_HWUI_ACCEL, false),
            highTempBrightness = prefs.getBoolean(KEY_HIGH_TEMP_BRIGHTNESS, false),
            gpuFull = prefs.getBoolean(KEY_GPU_FULL, false),
            breathMode = runCatching {
                BreathMode.valueOf(
                    prefs.getString(KEY_BREATH_MODE, BreathMode.OFF.name) ?: BreathMode.OFF.name,
                )
            }.getOrDefault(BreathMode.OFF),
            breathColor = prefs.getInt(KEY_BREATH_COLOR, 0xFFFFFF) and 0xFFFFFF,
            breathLevel = prefs.getInt(KEY_BREATH_LEVEL, 15).coerceIn(0, 15),
            breathImax = prefs.getInt(KEY_BREATH_IMAX, 2).coerceIn(0, 3),
            breathRiseMs = prefs.getInt(KEY_BREATH_RISE_MS, 770).coerceIn(0, 8300),
            breathHoldMs = prefs.getInt(KEY_BREATH_HOLD_MS, 1040).coerceIn(0, 8300),
            breathFallMs = prefs.getInt(KEY_BREATH_FALL_MS, 768).coerceIn(0, 8300),
            breathOffMs = prefs.getInt(KEY_BREATH_OFF_MS, 2496).coerceIn(0, 8300),
            breathCycle = prefs.getInt(KEY_BREATH_CYCLE, 0).coerceIn(0, 15),
            qboostRunning = prefs.getBoolean(KEY_QBOOST_RUNNING, false),
            qboostMin = qMin,
            qboostMax = qMax,
            mtkRunning = prefs.getBoolean(KEY_MTK_RUNNING, false),
            mtkFreqSelection = prefs.getString(KEY_MTK_FREQ_SELECTION, "").orEmpty(),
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
            .putBoolean(KEY_ENABLE_BLUR, settings.enableBlur)
            .putFloat(KEY_PAGE_SCALE, settings.pageScale.coerceIn(0.8f, 1.1f))
            .putBoolean(KEY_FLOATING_BOTTOM_BAR, settings.floatingBottomBar)
            .putBoolean(KEY_NAVIGATION_BADGE, settings.navigationBadge)
            .putBoolean(KEY_PREDICTIVE_BACK, settings.predictiveBack)
            .putBoolean(KEY_SWIPE_DISMISS, settings.swipeDismiss)
            .putString(KEY_PAGER_MODE, settings.pagerMode.name)
            .putBoolean(KEY_HWUI_ACCEL, settings.hwuiAccel)
            .putBoolean(KEY_HIGH_TEMP_BRIGHTNESS, settings.highTempBrightness)
            .putBoolean(KEY_GPU_FULL, settings.gpuFull)
            .putString(KEY_BREATH_MODE, settings.breathMode.name)
            .putInt(KEY_BREATH_COLOR, settings.breathColor and 0xFFFFFF)
            .putInt(KEY_BREATH_LEVEL, settings.breathLevel.coerceIn(0, 15))
            .putInt(KEY_BREATH_IMAX, settings.breathImax.coerceIn(0, 3))
            .putInt(KEY_BREATH_RISE_MS, settings.breathRiseMs.coerceIn(0, 8300))
            .putInt(KEY_BREATH_HOLD_MS, settings.breathHoldMs.coerceIn(0, 8300))
            .putInt(KEY_BREATH_FALL_MS, settings.breathFallMs.coerceIn(0, 8300))
            .putInt(KEY_BREATH_OFF_MS, settings.breathOffMs.coerceIn(0, 8300))
            .putInt(KEY_BREATH_CYCLE, settings.breathCycle.coerceIn(0, 15))
            .putBoolean(KEY_QBOOST_RUNNING, settings.qboostRunning)
            .putInt(KEY_QBOOST_MIN, settings.qboostMin.coerceIn(0, 100))
            .putInt(KEY_QBOOST_MAX, settings.qboostMax.coerceIn(settings.qboostMin.coerceIn(0, 100), 100))
            .putBoolean(KEY_MTK_RUNNING, settings.mtkRunning)
            .putString(KEY_MTK_FREQ_SELECTION, settings.mtkFreqSelection)
            .apply()
    }
}
