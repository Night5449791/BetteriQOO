package com.betteriqoo.manager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ColorPicker
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.TextFieldPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun BreathScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    settings: AppSettings,
    breathSupported: Boolean,
    rootReady: Boolean,
    lastLabel: String,
    lastOutput: String,
    onApply: (AppSettings) -> Unit,
    onReadRegisters: () -> Unit,
    onReadPins: () -> Unit,
    onWriteRegister: (String, String) -> Unit,
) {
    var draft by remember { mutableStateOf(settings) }
    LaunchedEffect(settings) { draft = settings }
    val enabled = breathSupported && rootReady
    val registerWritable = enabled && draft.breathMode != BreathMode.DREAM
    val addrState = remember { TextFieldState("32") }
    val valueState = remember { TextFieldState("0f") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("呼吸灯") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                OverlayDropdownPreference(
                    items = BreathMode.entries.map { it.label },
                    selectedIndex = draft.breathMode.ordinal.coerceIn(0, BreathMode.entries.lastIndex),
                    title = "呼吸灯模式",
                    summary = when {
                        !breathSupported ->
                            "仅支持 iQOO Z10x（当前机型：${android.os.Build.MODEL}），已禁用"
                        !rootReady -> "需要 KernelSU root 权限"
                        draft.breathMode == BreathMode.OFF -> "已关闭"
                        draft.breathMode == BreathMode.DREAM ->
                            "RGB 七色瞬变 · 约 350 ms/色 · 等级 ${draft.breathLevel}/15 · " +
                                BreathingLight.IMAX_LABELS[draft.breathImax.coerceIn(0, 3)]
                        else -> {
                            val mode = draft.breathMode.label
                            "$mode #%06X · 等级 %d/15 · %s".format(
                                draft.breathColor and 0xFFFFFF,
                                draft.breathLevel,
                                BreathingLight.IMAX_LABELS[draft.breathImax.coerceIn(0, 3)],
                            )
                        }
                    },
                    enabled = enabled,
                    onSelectedIndexChange = { index ->
                        val mode = BreathMode.entries.getOrElse(index) { BreathMode.OFF }
                        val updated = draft.copy(breathMode = mode)
                        draft = updated
                        onApply(updated)
                    },
                )
            }
        }

        item { SectionTitle("颜色") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (draft.breathMode == BreathMode.DREAM) {
                        Text(
                            text = "RGB 七色瞬变循环，约每 350 ms 切换一次；手动颜色只用于常亮和呼吸灯模式。",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BreathingLight.PRESET_COLORS.forEach { (rgb, _) ->
                                val selected = (draft.breathColor and 0xFFFFFF) == rgb
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF000000.toInt() or rgb))
                                        .then(
                                            if (selected) {
                                                Modifier.border(2.dp, MiuixTheme.colorScheme.onSurface, CircleShape)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable(enabled = enabled) {
                                            val mode = if (draft.breathMode == BreathMode.OFF) {
                                                BreathMode.CONSTANT
                                            } else {
                                                draft.breathMode
                                            }
                                            val updated = draft.copy(breathColor = rgb, breathMode = mode)
                                            draft = updated
                                            onApply(updated)
                                        },
                                )
                            }
                        }
                        Text(
                            text = "当前颜色 #%06X".format(draft.breathColor and 0xFFFFFF),
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        ColorPicker(
                            color = Color(0xFF000000.toInt() or (draft.breathColor and 0xFFFFFF)),
                            onColorChanged = { color ->
                                draft = draft.copy(breathColor = color.toArgb() and 0xFFFFFF)
                            },
                            showPreview = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(
                            text = "应用颜色",
                            onClick = {
                                val mode = if (draft.breathMode == BreathMode.OFF) {
                                    BreathMode.CONSTANT
                                } else {
                                    draft.breathMode
                                }
                                val updated = draft.copy(breathMode = mode)
                                draft = updated
                                onApply(updated)
                            },
                            enabled = enabled,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        item { SectionTitle("亮度与电流") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SliderPreference(
                    value = draft.breathLevel.toFloat(),
                    onValueChange = {
                        draft = draft.copy(breathLevel = it.roundToInt().coerceIn(0, 15))
                    },
                    onValueChangeFinished = { onApply(draft) },
                    title = "电流等级",
                    summary = "每通道 0–15，按颜色分量缩放",
                    valueText = "${draft.breathLevel}/15",
                    valueRange = 0f..15f,
                    steps = 14,
                    enabled = enabled,
                )
                OverlayDropdownPreference(
                    items = BreathingLight.IMAX_LABELS,
                    selectedIndex = draft.breathImax.coerceIn(0, 3),
                    title = "最大电流 (IMAX)",
                    summary = "5 / 10 / 15 / 30 mA，写入 0x04",
                    enabled = enabled,
                    onSelectedIndexChange = { index ->
                        val updated = draft.copy(breathImax = index.coerceIn(0, 3))
                        draft = updated
                        onApply(updated)
                    },
                )
            }
        }

        item { SectionTitle("呼吸时序") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SliderPreference(
                    value = draft.breathRiseMs.toFloat(),
                    onValueChange = {
                        draft = draft.copy(
                            breathRiseMs = (it / 10f).roundToInt() * 10,
                        )
                    },
                    onValueChangeFinished = { onApply(draft) },
                    title = "渐亮时间",
                    summary = "0–8300 ms（驱动 4 位档位）",
                    valueText = "${draft.breathRiseMs} ms",
                    valueRange = 0f..8300f,
                    enabled = enabled,
                )
                SliderPreference(
                    value = draft.breathHoldMs.toFloat(),
                    onValueChange = {
                        draft = draft.copy(
                            breathHoldMs = (it / 10f).roundToInt() * 10,
                        )
                    },
                    onValueChangeFinished = { onApply(draft) },
                    title = "保持时间",
                    summary = "0–8300 ms（驱动 4 位档位）",
                    valueText = "${draft.breathHoldMs} ms",
                    valueRange = 0f..8300f,
                    enabled = enabled,
                )
                SliderPreference(
                    value = draft.breathFallMs.toFloat(),
                    onValueChange = {
                        draft = draft.copy(
                            breathFallMs = (it / 10f).roundToInt() * 10,
                        )
                    },
                    onValueChangeFinished = { onApply(draft) },
                    title = "渐灭时间",
                    summary = "0–8300 ms（驱动 4 位档位）",
                    valueText = "${draft.breathFallMs} ms",
                    valueRange = 0f..8300f,
                    enabled = enabled,
                )
                SliderPreference(
                    value = draft.breathOffMs.toFloat(),
                    onValueChange = {
                        draft = draft.copy(
                            breathOffMs = (it / 10f).roundToInt() * 10,
                        )
                    },
                    onValueChangeFinished = { onApply(draft) },
                    title = "熄灭时间",
                    summary = "0–8300 ms（驱动 4 位档位）",
                    valueText = "${draft.breathOffMs} ms",
                    valueRange = 0f..8300f,
                    enabled = enabled,
                )
                if (draft.breathMode != BreathMode.DREAM) {
                    SliderPreference(
                        value = draft.breathCycle.toFloat(),
                        onValueChange = {
                            draft = draft.copy(breathCycle = it.roundToInt().coerceIn(0, 15))
                        },
                        onValueChangeFinished = { onApply(draft) },
                        title = "循环次数",
                        summary = "0 = 无限循环",
                        valueText = if (draft.breathCycle == 0) "无限" else "${draft.breathCycle} 次",
                        valueRange = 0f..15f,
                        steps = 14,
                        enabled = enabled,
                    )
                }
            }
        }

        item { SectionTitle("高级") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "读取寄存器",
                    summary = "cat ${BreathingLight.NODE_DIR}/reg",
                    onClick = onReadRegisters,
                    enabled = enabled,
                )
                ArrowPreference(
                    title = "读取引脚 / 芯片 ID",
                    summary = "cat iic_int_rst",
                    onClick = onReadPins,
                    enabled = enabled,
                )
                TextFieldPreference(
                    state = addrState,
                    title = "寄存器地址（hex）",
                    placeholder = "32",
                    enabled = registerWritable,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                TextFieldPreference(
                    state = valueState,
                    title = "寄存器值（hex）",
                    placeholder = "0f",
                    enabled = registerWritable,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                TextButton(
                    text = "写入寄存器",
                    onClick = {
                        onWriteRegister(
                            addrState.text.toString(),
                            valueState.text.toString(),
                        )
                    },
                    enabled = registerWritable,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item { RecentOutputSection(lastLabel, lastOutput) }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = if (breathSupported) {
                        "硬件：Awinic AW2027 三通道 RGB 恒流驱动（I2C 0x64，leds_aw2027 V1.0.2）。\n" +
                            "常亮/呼吸先进入对应模式，再用 reg 精确设置 R(0x32) / G(0x33) / B(0x31) 电流等级（0–15）；" +
                            "呼吸时序写入 0x37–0x3f（每通道 (rise<<4)|hold、(fall<<4)|off、cycle）。\n" +
                            "IMAX 写 0x04：0=5mA、1=10mA、2=15mA、3=30mA；PWM 固定 0xff。仅 iQOO Z10x（V2445A）可用，需要 root。"
                    } else {
                        "当前机型（${android.os.Build.MODEL}）不是 iQOO Z10x（V2445A），呼吸灯控制保持禁用。"
                    },
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
