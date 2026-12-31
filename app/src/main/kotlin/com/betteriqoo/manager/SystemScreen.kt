package com.betteriqoo.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SystemScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    loaded: Boolean,
    rootReady: Boolean,
    canAuto: Boolean,
    system: SystemState,
    bypass: BypassState,
    bypassLoaded: Boolean,
    keepSocValue: Float,
    onToggleBypass: (BypassKind, Boolean) -> Unit,
    onKeepSocChange: (Float) -> Unit,
    onKeepSocCommit: () -> Unit,
    onPersist: (Boolean) -> Unit,
    onDirector: (Boolean) -> Unit,
    lastLabel: String,
    lastOutput: String,
    onReboot: (String) -> Unit,
    onShutdown: () -> Unit,
    onLock: () -> Unit,
    onWake: () -> Unit,
    onToggleCpu: () -> Unit,
    onAnimations: (Boolean) -> Unit,
    hwuiAccel: Boolean,
    onHwuiAccel: (Boolean) -> Unit,
    highTempBrightness: Boolean,
    onHighTempBrightness: (Boolean) -> Unit,
    gpuFull: Boolean,
    onGpuFull: (Boolean) -> Unit,
    onRefresh120: (Boolean) -> Unit,
    onWifi: (Boolean) -> Unit,
    onData: (Boolean) -> Unit,
    onPrivateDns: (Int) -> Unit,
    onCpuInfo: () -> Unit,
    onProcesses: () -> Unit,
    onPorts: () -> Unit,
    onIpInfo: () -> Unit,
    onKillBackground: () -> Unit,
    onDoze: () -> Unit,
    onConnectivity: () -> Unit,
    onWifiInfo: () -> Unit,
) {
    val settingEnabled = loaded && canAuto
    val bypassEnabled = bypassLoaded && rootReady
    val keepSocParsed = remember(bypass.keepSoc) { parseKeepSocValue(bypass.keepSoc) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!loaded) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = if (canAuto) {
                            "正在读取系统状态与设置…"
                        } else {
                            "系统状态尚未读取：需要 KernelSU root 或 Shizuku 权限后刷新。"
                        },
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        item { SectionTitle("充电与旁路") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = bypass.gameOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.GAME, on) },
                    title = "旁路充电",
                    summary = if (!bypassLoaded) "状态未读取" else "使用电源直接供电，不经过电池",
                    enabled = bypassEnabled,
                )
                SwitchPreference(
                    checked = bypass.debugForceOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.DEBUG_FORCE, on) },
                    title = "强制旁路",
                    summary = if (!bypassLoaded) "状态未读取" else "强制启用旁路充电",
                    enabled = bypassEnabled,
                )
                SwitchPreference(
                    checked = bypass.disableChargeOn,
                    onCheckedChange = { on -> onToggleBypass(BypassKind.DISABLE_CHARGE, on) },
                    title = "停止充电",
                    summary = if (!bypassLoaded) "状态未读取" else "仅停止充电，不等同于旁路",
                    enabled = bypassEnabled,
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
                    enabled = bypassEnabled && keepSocParsed != null,
                )
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = bypass.persistOn,
                    onCheckedChange = onPersist,
                    title = "持久化旁路",
                    summary = "跨重启保留旁路配置（写入前会确认）",
                    enabled = bypassEnabled,
                )
                SwitchPreference(
                    checked = bypass.directorOn,
                    onCheckedChange = onDirector,
                    title = "系统直驱开关",
                    summary = "写入系统直驱设置（写入前会确认）",
                    enabled = bypassEnabled,
                )
            }
        }

        item { SectionTitle("性能与显示") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "CPU 调度器",
                    summary = if (!loaded) {
                        "状态未读取"
                    } else {
                        "当前：${system.governor} · 点击切换为 " +
                            if (system.governorIsPerformance) "schedutil" else "performance"
                    },
                    onClick = onToggleCpu,
                    enabled = loaded && rootReady,
                )
                SwitchPreference(
                    checked = system.refresh120,
                    onCheckedChange = onRefresh120,
                    title = "锁定 120Hz",
                    summary = "peak_refresh_rate / min_refresh_rate",
                    enabled = settingEnabled,
                )
                SwitchPreference(
                    checked = system.animationsOff,
                    onCheckedChange = onAnimations,
                    title = "关闭系统动画",
                    summary = "窗口、过渡与动画时长设为 0（恢复时写回 1.0）",
                    enabled = settingEnabled,
                )
                ArrowPreference(
                    title = "读取 CPU 频率与负载",
                    summary = "scaling_governor 与 /proc/loadavg",
                    onClick = onCpuInfo,
                )
            }
        }

        item { SectionTitle("Motion 调校") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = hwuiAccel,
                    onCheckedChange = onHwuiAccel,
                    title = "硬件合成加速",
                    summary = "debug.sf.hw / debug.sf.latch_unsignaled（仅写入设备已有属性）",
                    enabled = settingEnabled,
                )
                SwitchPreference(
                    checked = highTempBrightness,
                    onCheckedChange = onHighTempBrightness,
                    title = "解除高温降亮度",
                    summary = "pem_htp_level / brightness_for_pem / lock_screen_bright_on（仅写入设备已有键）",
                    enabled = settingEnabled,
                )
                SwitchPreference(
                    checked = gpuFull,
                    onCheckedChange = onGpuFull,
                    title = "满血显卡",
                    summary = "vivo 图形加速相关 system 设置（仅写入设备已有键）",
                    enabled = settingEnabled,
                )
            }
        }

        item { SectionTitle("网络") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = system.wifiOn,
                    onCheckedChange = onWifi,
                    title = "Wi-Fi",
                    summary = if (!loaded) "状态未读取" else "svc wifi enable / disable",
                    enabled = settingEnabled,
                )
                SwitchPreference(
                    checked = system.dataOn,
                    onCheckedChange = onData,
                    title = "移动数据",
                    summary = if (!loaded) "状态未读取" else "svc data enable / disable",
                    enabled = settingEnabled,
                )
                OverlayDropdownPreference(
                    items = system.privateDnsItems,
                    selectedIndex = system.privateDnsIndex,
                    title = "私人 DNS",
                    summary = if (!loaded) "状态未读取" else "当前：${system.dnsText()}",
                    onSelectedIndexChange = onPrivateDns,
                    enabled = settingEnabled,
                )
                ArrowPreference(
                    title = "网络状态",
                    summary = "dumpsys connectivity 前 100 行",
                    onClick = onConnectivity,
                )
                ArrowPreference(
                    title = "Wi-Fi 信息",
                    summary = "cmd wifi status 与 wlan0 地址",
                    onClick = onWifiInfo,
                )
            }
        }

        item { SectionTitle("系统与进程") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "进程列表",
                    summary = "ps -A 前 150 行",
                    onClick = onProcesses,
                )
                ArrowPreference(
                    title = "监听端口",
                    summary = "ss -tulpn",
                    onClick = onPorts,
                )
                ArrowPreference(
                    title = "IP / 路由",
                    summary = "ip addr 与 ip route",
                    onClick = onIpInfo,
                )
                ArrowPreference(
                    title = "结束后台进程",
                    summary = "am kill-all（执行前会确认）",
                    onClick = onKillBackground,
                    enabled = loaded && canAuto,
                )
                ArrowPreference(
                    title = "强制进入 Doze",
                    summary = "dumpsys deviceidle force-idle（需要 root，执行前会确认）",
                    onClick = onDoze,
                    enabled = loaded && rootReady,
                )
            }
        }

        item { SectionTitle("电源") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "重启设备",
                    summary = if (rootReady) "普通重启" else "需要 KernelSU root 权限",
                    onClick = { onReboot("") },
                    enabled = rootReady,
                )
                ArrowPreference(
                    title = "重启到 Recovery",
                    summary = if (rootReady) "reboot recovery" else "需要 KernelSU root 权限",
                    onClick = { onReboot("recovery") },
                    enabled = rootReady,
                )
                ArrowPreference(
                    title = "重启到 Bootloader",
                    summary = if (rootReady) "reboot bootloader" else "需要 KernelSU root 权限",
                    onClick = { onReboot("bootloader") },
                    enabled = rootReady,
                )
                ArrowPreference(
                    title = "关机",
                    summary = if (rootReady) "svc power shutdown" else "需要 KernelSU root 权限",
                    onClick = onShutdown,
                    enabled = rootReady,
                )
                ArrowPreference(
                    title = "立即锁屏",
                    summary = "input keyevent 26",
                    onClick = onLock,
                    enabled = canAuto,
                )
                ArrowPreference(
                    title = "唤醒屏幕",
                    summary = "input keyevent 224",
                    onClick = onWake,
                    enabled = canAuto,
                )
            }
        }

        item { RecentOutputSection(lastLabel, lastOutput) }
    }
}
