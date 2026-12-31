package com.betteriqoo.manager

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode

private val KEY_COLOR_VALUES: List<Int> = listOf(
    0,
    0xFFF44336.toInt(),
    0xFFE91E63.toInt(),
    0xFF9C27B0.toInt(),
    0xFF673AB7.toInt(),
    0xFF3F51B5.toInt(),
    0xFF2196F3.toInt(),
    0xFF00BCD4.toInt(),
    0xFF009688.toInt(),
    0xFF4FAF50.toInt(),
    0xFFFFEB3B.toInt(),
    0xFFFFC107.toInt(),
    0xFFFF9800.toInt(),
    0xFF795548.toInt(),
    0xFF607D8F.toInt(),
    0xFFFF9CA8.toInt(),
)

private val KEY_COLOR_LABELS: List<String> = listOf(
    "默认（跟随系统壁纸）",
    "红色",
    "粉色",
    "紫色",
    "深紫色",
    "靛蓝色",
    "蓝色",
    "青色",
    "蓝绿色",
    "绿色",
    "黄色",
    "琥珀色",
    "橙色",
    "棕色",
    "蓝灰色",
    "樱花粉",
)

@Composable
internal fun ThemeScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = settings.resolveDark(systemDark)
    val context = LocalContext.current
    val activity = LocalActivity.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ThemeModePreviews(settings = settings, isDark = isDark, onThemeMode = { mode ->
            onSettingsChange(settings.copy(themeMode = mode))
        }) }

        item { SectionTitle("主题模式") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = settings.themeMode == ThemeMode.SYSTEM,
                    onCheckedChange = { follow ->
                        val next = if (follow) {
                            ThemeMode.SYSTEM
                        } else if (isDark) {
                            ThemeMode.DARK
                        } else {
                            ThemeMode.LIGHT
                        }
                        onSettingsChange(settings.copy(themeMode = next))
                    },
                    title = "跟随系统",
                    summary = "根据系统深色模式自动切换浅色 / 深色界面",
                )
            }
        }

        item { SectionTitle("动态取色（Monet）") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = settings.monet,
                    onCheckedChange = { on -> onSettingsChange(settings.copy(monet = on)) },
                    title = "动态取色",
                    summary = "由壁纸 / 自定义主色生成整套 Miuix 配色",
                )
                if (settings.monet) {
                    val colorIndex = KEY_COLOR_VALUES.indexOf(settings.keyColor).takeIf { it >= 0 } ?: 0
                    OverlayDropdownPreference(
                        items = KEY_COLOR_LABELS,
                        selectedIndex = colorIndex,
                        title = "主色（Key color）",
                        summary = if (settings.keyColor == 0) {
                            "默认使用系统壁纸主色"
                        } else {
                            "使用自定义主色作为种子"
                        },
                        onSelectedIndexChange = { index ->
                            onSettingsChange(
                                settings.copy(keyColor = KEY_COLOR_VALUES.getOrElse(index) { 0 }),
                            )
                        },
                    )

                    val styles = ThemePaletteStyle.entries
                    OverlayDropdownPreference(
                        items = styles.map { it.label() },
                        selectedIndex = styles.indexOf(settings.paletteStyle).takeIf { it >= 0 } ?: 0,
                        title = "调色板风格",
                        summary = "Material You 调色方案：${settings.paletteStyle.name}",
                        onSelectedIndexChange = { index ->
                            onSettingsChange(
                                settings.copy(
                                    paletteStyle = styles.getOrElse(index) { ThemePaletteStyle.TonalSpot },
                                ),
                            )
                        },
                    )

                    val specs = ThemeColorSpec.entries
                    OverlayDropdownPreference(
                        items = specs.map {
                            if (it == ThemeColorSpec.Spec2025) "Spec 2025（实验）" else "Spec 2021"
                        },
                        selectedIndex = specs.indexOf(settings.colorSpec).takeIf { it >= 0 } ?: 0,
                        title = "色彩规范",
                        summary = "Spec 2025 仅 TonalSpot / Neutral / Vibrant / Expressive 生效，其余自动回退",
                        onSelectedIndexChange = { index ->
                            onSettingsChange(
                                settings.copy(
                                    colorSpec = specs.getOrElse(index) { ThemeColorSpec.Spec2021 },
                                ),
                            )
                        },
                    )
                }
            }
        }

        item { SectionTitle("显示") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = settings.pureBlack,
                    onCheckedChange = { on -> onSettingsChange(settings.copy(pureBlack = on)) },
                    title = "纯黑背景",
                    summary = "深色模式下将背景与卡片改为纯黑（AMOLED）",
                )
            }
        }

        item { SectionTitle("界面") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                val blurSupported = isRuntimeShaderSupported()
                SwitchPreference(
                    checked = settings.enableBlur && blurSupported,
                    onCheckedChange = { on -> onSettingsChange(settings.copy(enableBlur = on)) },
                    title = "模糊",
                    summary = if (blurSupported) {
                        "启用顶栏和底栏的模糊效果"
                    } else {
                        "当前设备不支持实时着色器模糊（需要 Android 13+）"
                    },
                    enabled = blurSupported,
                )
                var scaleValue by remember(settings.pageScale) {
                    mutableFloatStateOf(settings.pageScale.coerceIn(0.8f, 1.1f))
                }
                SliderPreference(
                    value = scaleValue,
                    onValueChange = { scaleValue = it },
                    onValueChangeFinished = {
                        onSettingsChange(settings.copy(pageScale = scaleValue.coerceIn(0.8f, 1.1f)))
                    },
                    title = "界面缩放",
                    summary = "调整全局显示比例",
                    valueText = "${(scaleValue * 100).roundToInt()}%",
                    valueRange = 0.8f..1.1f,
                    steps = 2,
                    showKeyPoints = true,
                    keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                    magnetThreshold = 0.02f,
                )
            }
        }

        item { SectionTitle("导航") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                OverlayDropdownPreference(
                    items = listOf("默认", "iOS"),
                    selectedIndex = if (settings.floatingBottomBar) 1 else 0,
                    title = "悬浮底栏",
                    summary = if (settings.floatingBottomBar) {
                        "iOS 风格悬浮胶囊底栏"
                    } else {
                        "Miuix 默认底栏"
                    },
                    onSelectedIndexChange = { index ->
                        onSettingsChange(settings.copy(floatingBottomBar = index == 1))
                    },
                )
                SwitchPreference(
                    checked = settings.navigationBadge,
                    onCheckedChange = { on -> onSettingsChange(settings.copy(navigationBadge = on)) },
                    title = "导航栏角标",
                    summary = "在底栏显示当前已开启的旁路 / 充电策略数量",
                )
                SwitchPreference(
                    checked = settings.predictiveBack,
                    onCheckedChange = { on ->
                        onSettingsChange(settings.copy(predictiveBack = on))
                        PredictiveBack.apply(context, on)
                        activity?.recreate()
                    },
                    title = "预测性返回手势",
                    summary = "启用对预测性返回手势的支持（切换后界面会重建）",
                )
                SwitchPreference(
                    checked = settings.swipeDismiss,
                    onCheckedChange = { on -> onSettingsChange(settings.copy(swipeDismiss = on)) },
                    title = "横移返回手势",
                    summary = "从屏幕边缘横移返回上一页",
                )
                OverlayDropdownPreference(
                    items = listOf("原生", "跨轴拦截"),
                    selectedIndex = settings.pagerMode.ordinal.coerceIn(0, 1),
                    title = "页面切换手势",
                    summary = if (settings.pagerMode == PagerInterceptionMode.CrossAxis) {
                        "跨轴拦截：横向滑动可打断滚动并切换页面"
                    } else {
                        "原生：使用 Compose 默认翻页手势"
                    },
                    onSelectedIndexChange = { index ->
                        onSettingsChange(
                            settings.copy(
                                pagerMode = PagerInterceptionMode.entries.getOrElse(index) {
                                    PagerInterceptionMode.CrossAxis
                                },
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ThemeModePreviews(
    settings: AppSettings,
    isDark: Boolean,
    onThemeMode: (ThemeMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemeModePreview(
            title = "浅色",
            dark = false,
            colors = previewMonetColors(settings, dark = false),
            selected = !isDark,
            onClick = { onThemeMode(ThemeMode.LIGHT) },
            modifier = Modifier.weight(1f),
        )
        ThemeModePreview(
            title = "深色",
            dark = true,
            colors = previewMonetColors(settings, dark = true),
            selected = isDark,
            onClick = { onThemeMode(ThemeMode.DARK) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ThemeModePreview(
    title: String,
    dark: Boolean,
    colors: Colors?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MiuixTheme.colorScheme.primary
    val shape = RoundedCornerShape(20.dp)
    Card(
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(bottom = 8.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .border(3.dp, if (selected) accent else Color.Transparent, shape)
                .padding(3.dp),
        ) {
            ThemeModeIllustration(
                dark = dark,
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp)),
            )
        }
        Text(
            text = title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 4.dp),
            color = if (selected) accent else MiuixTheme.colorScheme.onSurfaceSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemeModeIllustration(
    dark: Boolean,
    colors: Colors?,
    modifier: Modifier = Modifier,
) {
    val gradient = remember { Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))) }
    val panelColor = if (dark) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.2f)
    val lineColor = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
    Canvas(modifier = modifier) {
        if (colors == null) drawRect(brush = gradient) else drawRect(color = colors.background)

        val unitX = size.width / 680f
        val unitY = size.height / 680f
        val cornerUnit = minOf(unitX, unitY)
        repeat(2) { panel ->
            val top = 148f + 208f * panel
            val containerColor = if (panel == 0) colors?.secondaryContainerVariant else colors?.surfaceContainer
            val contentColor = if (panel == 0) colors?.onSecondaryContainerVariant else colors?.onSurfaceContainer
            drawRoundRect(
                color = containerColor ?: panelColor,
                topLeft = Offset(48f * unitX, top * unitY),
                size = Size(584f * unitX, 176f * unitY),
                cornerRadius = CornerRadius(44f * cornerUnit),
            )
            repeat(2) { line ->
                drawRoundRect(
                    color = contentColor ?: lineColor,
                    topLeft = Offset(112f * unitX, (top + 52f + 48f * line) * unitY),
                    size = Size((if (line == 0) 460f else 312f) * unitX, 24f * unitY),
                    cornerRadius = CornerRadius(12f * cornerUnit),
                )
            }
        }
    }
}

@Composable
private fun previewMonetColors(settings: AppSettings, dark: Boolean): Colors? {
    if (!settings.monet) return null
    val seed = rememberSeedColor(settings) ?: return null
    val controller = remember(seed, dark, settings.paletteStyle, settings.colorSpec) {
        ThemeController(
            colorSchemeMode = if (dark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
            keyColor = seed,
            isDark = dark,
            paletteStyle = settings.paletteStyle,
            colorSpec = settings.colorSpec,
        )
    }
    val colors = controller.currentColors()
    return if (dark && settings.pureBlack) {
        remember(colors) { colors.withPureBlackBackground() }
    } else {
        colors
    }
}
