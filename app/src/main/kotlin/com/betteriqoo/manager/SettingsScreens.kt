package com.betteriqoo.manager

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    device: DeviceSnapshot,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onRefreshDevice: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenTerminal: () -> Unit,
    onClearLog: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("外观") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                OverlayDropdownPreference(
                    items = ThemeMode.entries.map { it.label },
                    selectedIndex = settings.themeMode.ordinal,
                    title = "主题模式",
                    summary = "跟随系统、浅色或深色界面",
                    onSelectedIndexChange = { index ->
                        onSettingsChange(
                            settings.copy(
                                themeMode = ThemeMode.entries.getOrElse(index) { ThemeMode.SYSTEM },
                            ),
                        )
                    },
                )
                SwitchPreference(
                    checked = settings.pureBlack,
                    onCheckedChange = { on -> onSettingsChange(settings.copy(pureBlack = on)) },
                    title = "纯黑背景",
                    summary = "深色模式下使用纯黑背景（AMOLED）",
                )
            }
        }

        item { SectionTitle("执行与权限") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                OverlayDropdownPreference(
                    items = ExecMode.entries.map { it.label },
                    selectedIndex = settings.defaultExecMode.ordinal,
                    title = "默认执行方式",
                    summary = "界面操作与终端默认使用的执行通道",
                    onSelectedIndexChange = { index ->
                        onSettingsChange(
                            settings.copy(
                                defaultExecMode = ExecMode.entries.getOrElse(index) { ExecMode.AUTO },
                            ),
                        )
                    },
                )
                ArrowPreference(
                    title = "KernelSU root",
                    summary = if (device.root) {
                        "已授权 · uid=0，可执行 root 命令 · 点击重新检测"
                    } else {
                        "未授权 · 点击重新检测（请在 KernelSU 弹窗中允许）"
                    },
                    onClick = onRefreshDevice,
                )
                ArrowPreference(
                    title = "Shizuku",
                    summary = "${shizukuSummary(device.shizuku)} · 点击请求 / 刷新权限",
                    onClick = onRequestShizuku,
                )
            }
        }

        item { SectionTitle("工具") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "应用管理",
                    summary = "启动、查看详情、停用、卸载与列出应用",
                    onClick = onOpenApps,
                )
                ArrowPreference(
                    title = "终端",
                    summary = "Shell 命令、Logcat 与输出日志",
                    onClick = onOpenTerminal,
                )
                ArrowPreference(
                    title = "清空输出日志",
                    summary = "仅清空本应用的输出记录，不影响系统",
                    onClick = onClearLog,
                )
            }
        }

        item { SectionTitle("关于") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Better iQOO 1.0",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "面向 vivo V2445A / iQOO Z10x 的本地设备管理工具，优先使用 KernelSU root，并以 Shizuku shell 作为回退。",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${device.model} · Android ${device.android} (SDK ${device.sdk}) · 内核 ${device.kernel}",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AppsScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    pkg: String,
    onPkgChange: (String) -> Unit,
    lastLabel: String,
    lastOutput: String,
    onLaunch: () -> Unit,
    onDetails: () -> Unit,
    onForceStop: () -> Unit,
    onClear: () -> Unit,
    onDisable: () -> Unit,
    onEnable: () -> Unit,
    onUninstall: () -> Unit,
    onListThirdParty: () -> Unit,
    onListAll: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("目标应用") }
        item {
            TextField(
                value = pkg,
                onValueChange = onPkgChange,
                label = "应用包名（如 com.vivo.gamecube）",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "启动应用",
                    summary = "通过 Launcher Intent 打开",
                    onClick = onLaunch,
                )
                ArrowPreference(
                    title = "查看应用详情",
                    summary = "dumpsys package 前 120 行",
                    onClick = onDetails,
                )
                ArrowPreference(
                    title = "强制停止",
                    summary = "am force-stop（会丢失未保存状态）",
                    onClick = onForceStop,
                )
                ArrowPreference(
                    title = "清除应用数据",
                    summary = "pm clear（不可恢复）",
                    onClick = onClear,
                )
                ArrowPreference(
                    title = "停用应用",
                    summary = "pm disable-user --user 0",
                    onClick = onDisable,
                )
                ArrowPreference(
                    title = "启用应用",
                    summary = "pm enable",
                    onClick = onEnable,
                )
                ArrowPreference(
                    title = "卸载应用（当前用户）",
                    summary = "pm uninstall --user 0",
                    onClick = onUninstall,
                )
            }
        }

        item { SectionTitle("已安装应用") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "第三方应用",
                    summary = "pm list packages -3",
                    onClick = onListThirdParty,
                )
                ArrowPreference(
                    title = "全部应用",
                    summary = "pm list packages",
                    onClick = onListAll,
                )
            }
        }

        item { RecentOutputSection(lastLabel, lastOutput) }
    }
}

@Composable
internal fun TerminalScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    command: String,
    onCommandChange: (String) -> Unit,
    execModeIndex: Int,
    onExecModeChange: (Int) -> Unit,
    log: String,
    lastLabel: String,
    lastOutput: String,
    onExecute: () -> Unit,
    onLogcat: () -> Unit,
    onDeviceInfo: () -> Unit,
    onClearLog: () -> Unit,
) {
    val shownLog = remember(log) {
        if (log.isEmpty()) {
            "还没有输出。执行任意操作后会显示在这里。"
        } else if (log.length > 6000) {
            log.take(6000) + "\n…（更早的记录已省略）"
        } else {
            log
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("命令") }
        item {
            TextField(
                value = command,
                onValueChange = onCommandChange,
                label = "Shell 命令",
                singleLine = false,
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TabRow(
                    tabs = ExecMode.entries.map { it.label },
                    selectedTabIndex = execModeIndex,
                    onTabSelected = onExecModeChange,
                    minWidth = 62.dp,
                    itemSpacing = 6.dp,
                    height = 48.dp,
                    indication = LocalIndication.current,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    text = "按所选模式执行",
                    onClick = onExecute,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item { SectionTitle("快捷工具") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "Logcat 最近 300 行",
                    summary = "logcat -d -t 300",
                    onClick = onLogcat,
                )
                ArrowPreference(
                    title = "读取设备与 root 信息",
                    summary = "id、机型、版本与 KernelSU 目录",
                    onClick = onDeviceInfo,
                )
                ArrowPreference(
                    title = "清空输出日志",
                    summary = "只清空本应用的记录，不影响系统",
                    onClick = onClearLog,
                )
            }
        }

        item { SectionTitle("完整输出") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                SelectionContainer {
                    Text(
                        text = shownLog,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        item { RecentOutputSection(lastLabel, lastOutput) }
    }
}
