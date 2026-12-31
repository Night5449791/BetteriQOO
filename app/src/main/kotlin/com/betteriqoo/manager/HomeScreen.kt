package com.betteriqoo.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
internal fun HomeScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    device: DeviceSnapshot,
    bypass: BypassState,
    bypassLoaded: Boolean,
    keepSocValue: Float,
    onRefresh: () -> Unit,
    onToggleBypass: (BypassKind, Boolean) -> Unit,
    onKeepSocChange: (Float) -> Unit,
    onKeepSocCommit: () -> Unit,
    onPersist: (Boolean) -> Unit,
    onDirector: (Boolean) -> Unit,
) {
    val controlsEnabled = bypassLoaded && device.root
    val keepSocParsed = remember(bypass.keepSoc) { parseKeepSocValue(bypass.keepSoc) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            HomeStatusCard(device = device, onRefresh = onRefresh)
        }

        item { SectionTitle("旁路充电") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = bypass.gameOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.GAME, on) },
                    title = "旁路充电",
                    summary = if (!bypassLoaded) "状态未读取" else "使用电源直接供电，不经过电池",
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.debugForceOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.DEBUG_FORCE, on) },
                    title = "强制旁路",
                    summary = if (!bypassLoaded) "状态未读取" else "强制启用旁路充电",
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.disableChargeOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.DISABLE_CHARGE, on) },
                    title = "停止充电",
                    summary = if (!bypassLoaded) "状态未读取" else "仅停止充电，不等同于旁路",
                    enabled = controlsEnabled,
                )
                SliderPreference(
                    value = keepSocValue,
                    onValueChange = onKeepSocChange,
                    onValueChangeFinished = { onKeepSocCommit() },
                    title = "充电上限",
                    summary = when {
                        !bypassLoaded -> "状态未读取"
                        keepSocParsed == null -> "keep_soc 原始值：${bypass.keepSoc}"
                        else -> "达到上限后停止充电"
                    },
                    valueText = "${keepSocValue.toInt()}%",
                    valueRange = 80f..100f,
                    steps = 3,
                    enabled = controlsEnabled && keepSocParsed != null,
                )
            }
        }

        item { SectionTitle("充电策略") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = bypass.persistOn,
                    onCheckedChange = onPersist,
                    title = "持久化旁路",
                    summary = "跨重启保留旁路配置（写入前会确认）",
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.directorOn,
                    onCheckedChange = onDirector,
                    title = "系统直驱开关",
                    summary = "写入系统直驱设置（写入前会确认）",
                    enabled = controlsEnabled,
                )
            }
        }
    }
}

@Composable
private fun HomeStatusCard(device: DeviceSnapshot, onRefresh: () -> Unit) {
    val dark = isMiuixDark()
    val colors = if (device.root) {
        CardDefaults.defaultColors(
            color = if (dark) HeroColors.DarkGreen else HeroColors.LightGreen,
            contentColor = MiuixTheme.colorScheme.onSurfaceContainer,
        )
    } else {
        CardDefaults.defaultColors(
            color = if (dark) HeroColors.DarkRed else HeroColors.LightRed,
            contentColor = MiuixTheme.colorScheme.onSurfaceContainer,
        )
    }
    val iconTint = if (device.root) {
        if (dark) Color(0xFF5FD97F) else Color(0xFF36B95C)
    } else {
        MiuixTheme.colorScheme.error
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = colors,
        onClick = onRefresh,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (device.root) "KernelSU 已授权" else "KernelSU 未授权",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${device.model} · Android ${device.android}",
                    fontSize = 14.sp,
                )
                Text(
                    text = "电量 ${device.batteryCapacity} · ${device.batteryStatus}",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (!device.root) {
                    Text(
                        text = "Shizuku：${shizukuSummary(device.shizuku)}",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Icon(
                imageVector = if (device.root) {
                    Icons.Rounded.CheckCircleOutline
                } else {
                    Icons.Rounded.ErrorOutline
                },
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = iconTint,
            )
        }
    }
}
