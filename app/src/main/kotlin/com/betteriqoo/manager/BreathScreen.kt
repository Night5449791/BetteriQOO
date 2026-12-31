package com.betteriqoo.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun BreathScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    breathMode: BreathMode,
    breathSupported: Boolean,
    rootReady: Boolean,
    onBreathMode: (BreathMode) -> Unit,
) {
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
                    selectedIndex = breathMode.ordinal.coerceIn(0, BreathMode.entries.lastIndex),
                    title = "呼吸灯模式",
                    summary = when {
                        !breathSupported ->
                            "仅支持 iQOO Z10x（当前机型：${android.os.Build.MODEL}），已禁用"
                        !rootReady -> "需要 KernelSU root 权限"
                        breathMode == BreathMode.OFF -> "已关闭"
                        breathMode == BreathMode.CONSTANT -> "常亮（led_on）"
                        else -> "呼吸灯（led_breath）"
                    },
                    enabled = breathSupported && rootReady,
                    onSelectedIndexChange = { index ->
                        onBreathMode(BreathMode.entries.getOrElse(index) { BreathMode.OFF })
                    },
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = if (breathSupported) {
                        "硬件节点：${BreathingLight.NODE_DIR}\n" +
                            "常亮写入 led_on=1；呼吸灯写入 led_breath=1（渐亮 770ms / 保持 1040ms / 渐灭 768ms / 熄灭 2496ms）；" +
                            "关闭时同时清零 led_on、led_breath 与三通道节点。"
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
