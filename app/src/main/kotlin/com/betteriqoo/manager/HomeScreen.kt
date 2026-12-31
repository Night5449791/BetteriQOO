package com.betteriqoo.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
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
    module: String,
    onModuleChange: (String) -> Unit,
    lastLabel: String,
    lastOutput: String,
    onRefresh: () -> Unit,
    onToggleBypass: (BypassKind, Boolean) -> Unit,
    onKeepSocChange: (Float) -> Unit,
    onKeepSocCommit: () -> Unit,
    onPersist: (Boolean) -> Unit,
    onDirector: (Boolean) -> Unit,
    onBypassDmesg: () -> Unit,
    onModuleList: () -> Unit,
    onModuleLog: () -> Unit,
    onDisableModule: () -> Unit,
    onEnableModule: () -> Unit,
    onRootDetails: () -> Unit,
    onBatteryDetails: () -> Unit,
) {
    val controlsEnabled = bypassLoaded && device.root
    val keepSocParsed = remember(bypass.keepSoc) { parseKeepSocValue(bypass.keepSoc) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            RootStatusCard(device = device, onRefresh = onRefresh)
        }
        item {
            DeviceInfoCard(device = device)
        }
        item {
            BatteryCard(device = device)
        }

        item { SectionTitle("旁路充电") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = bypass.gameOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.GAME, on) },
                    title = "旁路充电",
                    summary = if (!bypassLoaded) {
                        "状态未读取"
                    } else {
                        "game_bypass_charge_flag · 使用电源直接供电"
                    },
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.debugForceOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.DEBUG_FORCE, on) },
                    title = "强制旁路",
                    summary = if (!bypassLoaded) "状态未读取" else "vfcs debug_force_bypass",
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.disableChargeOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.DISABLE_CHARGE, on) },
                    title = "停止充电",
                    summary = if (!bypassLoaded) {
                        "状态未读取"
                    } else {
                        "disable_charge · 仅停止充电，不等同于旁路"
                    },
                    enabled = controlsEnabled,
                )
                SliderPreference(
                    value = keepSocValue,
                    onValueChange = onKeepSocChange,
                    onValueChangeFinished = { onKeepSocCommit() },
                    title = "充电上限",
                    summary = when {
                        !bypassLoaded -> "状态未读取"
                        keepSocParsed == null -> "keep_soc 原始值：${bypass.keepSoc}（无法解析为 80–100）"
                        else -> "keep_soc = ${bypass.keepSoc} · keep_chg_soc = ${bypass.keepChgSoc}"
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
                    summary = "persist.vivo.* 属性 · 跨重启保留（写入前会确认）",
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.directorOn,
                    onCheckedChange = onDirector,
                    title = "系统直驱开关",
                    summary = "settings_battery_charge_director_game_cube · 写入前会确认",
                    enabled = controlsEnabled,
                )
            }
        }

        item { SectionTitle("KernelSU 模块") }
        item {
            TextField(
                value = module,
                onValueChange = onModuleChange,
                label = "模块 ID",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "模块列表",
                    summary = "读取 /data/adb/modules 与 module.prop",
                    onClick = onModuleList,
                )
                ArrowPreference(
                    title = "模块日志",
                    summary = "/data/adb/modules/${module.trim()}/data/log.log（最后 100 行）",
                    onClick = onModuleLog,
                )
                ArrowPreference(
                    title = "停用模块",
                    summary = "创建 disable 标记，重启后生效",
                    onClick = onDisableModule,
                )
                ArrowPreference(
                    title = "启用模块",
                    summary = "移除 disable 标记，重启后生效",
                    onClick = onEnableModule,
                )
            }
        }

        item { SectionTitle("诊断") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "旁路内核日志",
                    summary = "dmesg 最近 20 条 GAME_BYPASS / byps 记录",
                    onClick = onBypassDmesg,
                )
                ArrowPreference(
                    title = "电池与旁路详情",
                    summary = "dumpsys battery、节点、vivo 属性与 settings",
                    onClick = onBatteryDetails,
                )
                ArrowPreference(
                    title = "KernelSU / root 详情",
                    summary = "id、su -v、/data/adb 与 /proc/version",
                    onClick = onRootDetails,
                )
            }
        }

        item { RecentOutputSection(lastLabel, lastOutput) }
    }
}

@Composable
private fun RootStatusCard(device: DeviceSnapshot, onRefresh: () -> Unit) {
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
        Box(modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = if (device.root) Icons.Rounded.CheckCircleOutline else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 8.dp)
                    .size(104.dp),
                tint = iconTint.copy(alpha = 0.85f),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Text(
                    text = if (device.root) "KernelSU 已授权" else "KernelSU 未授权",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (device.root) {
                        "uid=0 · 已连接 root 执行通道"
                    } else {
                        "点击重新检测，或在 KernelSU 弹窗中允许授权"
                    },
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Shizuku：${shizukuSummary(device.shizuku)}",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun DeviceInfoCard(device: DeviceSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        InfoRow(
            icon = Icons.Rounded.Devices,
            title = "设备型号",
            content = device.model,
        )
        InfoRow(
            icon = Icons.Rounded.Info,
            title = "系统版本",
            content = "Android ${device.android} · SDK ${device.sdk}",
        )
        InfoRow(
            icon = Icons.Rounded.Build,
            title = "内核版本",
            content = device.kernel,
            bottomPadding = 0.dp,
        )
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    title: String,
    content: String,
    bottomPadding: androidx.compose.ui.unit.Dp = 20.dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            modifier = Modifier
                .padding(end = 14.dp)
                .size(24.dp),
            tint = MiuixTheme.colorScheme.onSurface,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = content,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun BatteryCard(device: DeviceSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            MetricCell("电量", device.batteryCapacity, Modifier.weight(1f))
            MetricCell("状态", device.batteryStatus, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            MetricCell("电流", device.batteryCurrent, Modifier.weight(1f))
            MetricCell("温度", device.batteryTemp, Modifier.weight(1f))
        }
    }
}
