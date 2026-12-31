package com.betteriqoo.manager

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
internal fun BetterIqooApp(resumeTick: Int) {
    val tabs = remember {
        listOf(
            TabSpec("设备", "设备状态与模块", Icons.Rounded.Devices),
            TabSpec("旁路", "旁路充电控制", Icons.Rounded.Bolt),
            TabSpec("系统", "性能、网络与电源", Icons.Rounded.Tune),
            TabSpec("应用", "应用管理", Icons.Rounded.Apps),
            TabSpec("终端", "Shell 与 Logcat", Icons.Rounded.Terminal),
        )
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val currentTab by rememberUpdatedState(selectedTab)
    val scrollBehavior = key(selectedTab) { MiuixScrollBehavior(rememberTopAppBarState()) }

    var device by remember { mutableStateOf(DeviceSnapshot()) }
    var bypass by remember { mutableStateOf(BypassState()) }
    var bypassLoaded by remember { mutableStateOf(false) }
    var keepSocValue by remember { mutableFloatStateOf(80f) }
    var system by remember { mutableStateOf(SystemState()) }
    var systemLoaded by remember { mutableStateOf(false) }
    var rootReady by remember { mutableStateOf(false) }
    var pkg by rememberSaveable { mutableStateOf("com.vivo.gamecube") }
    var module by rememberSaveable { mutableStateOf("QSC_Battery") }
    var command by rememberSaveable {
        mutableStateOf("id; getprop ro.product.model; getprop ro.build.version.release")
    }
    var execModeIndex by rememberSaveable { mutableIntStateOf(0) }
    var log by rememberSaveable { mutableStateOf("") }
    var lastLabel by rememberSaveable { mutableStateOf("") }
    var lastOutput by rememberSaveable { mutableStateOf("") }
    var busyCount by remember { mutableIntStateOf(0) }
    var confirmRequest by remember { mutableStateOf<ConfirmRequest?>(null) }
    var confirmVisible by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val opMutex = remember { Mutex() }
    val scope = rememberCoroutineScope()

    fun append(line: String) {
        log = (line + "\n" + log).take(24000)
    }

    fun notify(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(message = message, withDismissAction = true)
        }
    }

    fun reportError(message: String) {
        append("[error] $message")
        lastLabel = "参数错误"
        lastOutput = message
        notify(message)
    }

    fun askConfirm(
        title: String,
        message: String,
        confirmLabel: String,
        danger: Boolean = true,
        action: () -> Unit,
    ) {
        confirmRequest = ConfirmRequest(title, message, confirmLabel, danger, action)
        confirmVisible = true
    }

    fun runTask(label: String, onDone: ((String) -> Unit)? = null, block: () -> String) {
        append("▶ $label")
        lastLabel = label
        lastOutput = "执行中…"
        busyCount += 1
        scope.launch {
            val out = withContext(Dispatchers.IO) {
                opMutex.withLock {
                    runCatching(block).getOrElse { "[${it.javaClass.simpleName}] ${it.message}" }
                }
            }
            append(out)
            lastLabel = label
            lastOutput = out.ifBlank { "（无输出）" }
            val errorLine = out.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("[error]") }
                ?.removePrefix("[error]")
                ?.trim()
            val exitFailed = out.lineSequence().any { it.trim().matches(Regex("\\[exit \\d+]")) }
            when {
                !errorLine.isNullOrEmpty() -> notify("$label：$errorLine")
                exitFailed -> notify("「$label」执行失败，详情见最近输出")
            }
            runCatching { onDone?.invoke(out) }
            busyCount = (busyCount - 1).coerceAtLeast(0)
        }
    }

    fun runCmd(label: String, cmd: String, rootOnly: Boolean = false) {
        runTask(label) {
            if (rootOnly) {
                if (!rootReady && !Shell.rootAvailable()) {
                    "[error] 需要 KernelSU root 权限"
                } else {
                    Shell.run(cmd, true)
                }
            } else {
                execAuto(cmd, rootReady)
            }
        }
    }

    fun runShizuku(label: String, cmd: String) {
        runTask(label) {
            ShizukuBridge.runShell(cmd) ?: "[error] Shizuku 未就绪或未授权"
        }
    }

    fun refreshDevice(showOutput: Boolean = true) {
        if (showOutput) {
            append("▶ 读取设备状态")
            lastLabel = "读取设备状态"
            lastOutput = "执行中…"
            busyCount += 1
        }
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                opMutex.withLock {
                    runCatching { readDeviceSnapshot() }.getOrNull()
                }
            }
            if (snapshot != null) {
                device = snapshot
                rootReady = snapshot.root
                val loadedBypass = snapshot.bypass
                if (loadedBypass != null) {
                    bypass = loadedBypass
                    bypassLoaded = true
                    parseKeepSocValue(loadedBypass.keepSoc)?.let { keepSocValue = it }
                } else {
                    bypassLoaded = false
                }
            }
            if (showOutput) {
                val text = snapshot?.summaryText() ?: "[error] 读取设备状态失败"
                append(text)
                lastLabel = "读取设备状态"
                lastOutput = text
                if (snapshot == null) notify("读取设备状态失败，请检查权限后重试")
                busyCount = (busyCount - 1).coerceAtLeast(0)
            }
        }
    }

    fun refreshBypass(showOutput: Boolean = true) {
        if (showOutput) {
            append("▶ 读取旁路状态")
            lastLabel = "读取旁路状态"
            lastOutput = "执行中…"
            busyCount += 1
        }
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                opMutex.withLock {
                    runCatching { loadBypass() }.getOrNull()
                }
            }
            if (loaded != null) {
                bypass = loaded
                bypassLoaded = true
                parseKeepSocValue(loaded.keepSoc)?.let { keepSocValue = it }
            }
            if (showOutput) {
                val text = loaded?.summaryText()
                    ?: "[error] 无法读取旁路节点（需要 KernelSU root 权限）"
                append(text)
                lastLabel = "读取旁路状态"
                lastOutput = text
                if (loaded == null) notify("读取旁路状态需要 KernelSU root 权限")
                busyCount = (busyCount - 1).coerceAtLeast(0)
            }
        }
    }

    fun refreshSystem(showOutput: Boolean = true, fallback: SystemState? = null) {
        if (showOutput) {
            append("▶ 读取系统状态")
            lastLabel = "读取系统状态"
            lastOutput = "执行中…"
            busyCount += 1
        }
        val currentRoot = rootReady
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                opMutex.withLock {
                    runCatching { readSystemState(currentRoot) }.getOrNull()
                }
            }
            if (loaded != null) {
                system = loaded
                systemLoaded = true
            } else if (fallback != null) {
                system = fallback
            }
            if (showOutput) {
                val text = (loaded ?: fallback)?.summaryText()
                    ?: "[error] 无法读取系统设置（需要 KernelSU root 或 Shizuku 权限）"
                append(text)
                lastLabel = "读取系统状态"
                lastOutput = text
                if (loaded == null) notify("读取系统状态需要 KernelSU root 或 Shizuku 权限")
                busyCount = (busyCount - 1).coerceAtLeast(0)
            }
        }
    }

    fun toggleBypass(kind: BypassKind, on: Boolean) {
        val previous = bypass
        val wasOn = when (kind) {
            BypassKind.GAME -> previous.gameOn
            BypassKind.DEBUG_FORCE -> previous.debugForceOn
            BypassKind.DISABLE_CHARGE -> previous.disableChargeOn
        }
        bypass = previous.with(kind, on)
        val label = when (kind) {
            BypassKind.GAME -> if (on) "开启旁路充电" else "关闭旁路充电"
            BypassKind.DEBUG_FORCE -> if (on) "开启强制旁路" else "关闭强制旁路"
            BypassKind.DISABLE_CHARGE -> if (on) "停止充电" else "恢复充电"
        }
        val value = if (on) "1" else "0"
        runTask(
            label = label,
            block = {
                if (!rootReady && !Shell.rootAvailable()) {
                    "[error] 需要 KernelSU root 权限"
                } else {
                    Shell.run("echo $value > ${kind.node}; ${readBypassCommand()}", true)
                }
            },
            onDone = { out ->
                val parsed = parseBypass(out)
                if (parsed != null) {
                    bypass = parsed
                    bypassLoaded = true
                    parseKeepSocValue(parsed.keepSoc)?.let { keepSocValue = it }
                } else {
                    bypass = bypass.with(kind, wasOn)
                }
            },
        )
    }

    fun commitKeepSoc() {
        val target = keepSocValue.toInt().coerceIn(80, 100)
        val previous = bypass
        val previousSlider = parseKeepSocValue(previous.keepSoc) ?: keepSocValue
        keepSocValue = target.toFloat()
        runTask(
            label = "设置充电上限 $target%",
            block = {
                if (!rootReady && !Shell.rootAvailable()) {
                    "[error] 需要 KernelSU root 权限"
                } else {
                    Shell.run(
                        "echo $target > /sys/class/cms_class/keep_soc; " +
                            "settings put secure smart_charge_upper_value $target; " +
                            readBypassCommand(),
                        true,
                    )
                }
            },
            onDone = { out ->
                val parsed = parseBypass(out)
                if (parsed != null) {
                    bypass = parsed
                    bypassLoaded = true
                    parseKeepSocValue(parsed.keepSoc)?.let { keepSocValue = it }
                } else {
                    keepSocValue = previousSlider
                }
            },
        )
    }

    fun applySystemChange(
        label: String,
        optimistic: SystemState,
        revert: (SystemState) -> SystemState,
        commandText: String,
        rootOnly: Boolean = false,
    ) {
        system = optimistic
        runTask(
            label = label,
            block = {
                if (rootOnly) {
                    if (!rootReady && !Shell.rootAvailable()) {
                        "[error] 需要 KernelSU root 权限"
                    } else {
                        Shell.run(commandText, true)
                    }
                } else {
                    execAuto(commandText, rootReady)
                }
            },
            onDone = { out ->
                val failed = out.contains("[error]") || out.contains("[exit ")
                if (failed) {
                    system = revert(system)
                } else {
                    refreshSystem(showOutput = false)
                }
            },
        )
    }

    fun setPersistBypass(on: Boolean) {
        val previous = bypass
        bypass = previous.copy(persistOn = on)
        val command = if (on) {
            "setprop persist.vivo.all_bypass_charge_support 1; " +
                "setprop persist.vivo.game_bypass_charge_support 1; " +
                "setprop persist.vivo.game_bypass_charge_flag 1"
        } else {
            "setprop persist.vivo.game_bypass_charge_flag 0"
        }
        runTask(
            label = if (on) "启用持久化旁路" else "关闭持久化旁路",
            block = {
                if (!rootReady && !Shell.rootAvailable()) {
                    "[error] 需要 KernelSU root 权限"
                } else {
                    Shell.run("$command; ${readBypassCommand()}", true)
                }
            },
            onDone = { out ->
                val parsed = parseBypass(out)
                if (parsed != null) {
                    bypass = parsed
                    bypassLoaded = true
                    parseKeepSocValue(parsed.keepSoc)?.let { keepSocValue = it }
                } else {
                    bypass = bypass.copy(persistOn = previous.persistOn)
                }
            },
        )
    }

    fun setDirector(on: Boolean) {
        val previous = bypass
        bypass = previous.copy(directorOn = on)
        val value = if (on) 1 else 0
        runTask(
            label = if (on) "开启系统直驱开关" else "关闭系统直驱开关",
            block = {
                if (!rootReady && !Shell.rootAvailable()) {
                    "[error] 需要 KernelSU root 权限"
                } else {
                    Shell.run(
                        "settings put secure settings_battery_charge_director_game_cube $value; " +
                            readBypassCommand(),
                        true,
                    )
                }
            },
            onDone = { out ->
                val parsed = parseBypass(out)
                if (parsed != null) {
                    bypass = parsed
                    bypassLoaded = true
                    parseKeepSocValue(parsed.keepSoc)?.let { keepSocValue = it }
                } else {
                    bypass = bypass.copy(directorOn = previous.directorOn)
                }
            },
        )
    }

    fun safePackage(): String? {
        val value = pkg.trim()
        if (!value.matches(Regex("[A-Za-z0-9_.]+"))) {
            reportError("无效包名：$value")
            return null
        }
        return value
    }

    fun safeModule(): String? {
        val value = module.trim()
        if (!value.matches(Regex("[A-Za-z0-9_.-]+"))) {
            reportError("无效模块 ID：$value")
            return null
        }
        return value
    }

    LaunchedEffect(Unit) { refreshDevice(showOutput = false) }

    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            1 -> refreshBypass(false)
            2 -> refreshSystem(false)
        }
    }

    LaunchedEffect(resumeTick) {
        if (resumeTick > 1) {
            refreshDevice(false)
            when (selectedTab) {
                1 -> refreshBypass(false)
                2 -> refreshSystem(false)
            }
        }
    }

    DisposableEffect(Unit) {
        ShizukuBridge.onPermissionResult = {
            scope.launch {
                refreshDevice(false)
                when (currentTab) {
                    1 -> refreshBypass(false)
                    2 -> refreshSystem(false)
                }
            }
        }
        onDispose { ShizukuBridge.onPermissionResult = null }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = "Better iQOO",
                subtitle = tabs[selectedTab].subtitle,
                scrollBehavior = scrollBehavior,
                actions = {
                    if (busyCount > 0) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .semantics { contentDescription = "正在执行" },
                            size = 18.dp,
                        )
                    }
                    if (selectedTab <= 2) {
                        IconButton(
                            onClick = {
                                when (selectedTab) {
                                    0 -> refreshDevice(true)
                                    1 -> refreshBypass(true)
                                    2 -> refreshSystem(true)
                                }
                            },
                            enabled = busyCount == 0,
                            modifier = Modifier.padding(end = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "刷新当前页",
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = tab.icon,
                        label = tab.label,
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val scrollConnection = scrollBehavior.nestedScrollConnection
        when (selectedTab) {
            0 -> DeviceScreen(
                contentPadding = padding,
                scrollConnection = scrollConnection,
                device = device,
                module = module,
                onModuleChange = { module = it },
                lastLabel = lastLabel,
                lastOutput = lastOutput,
                onRefresh = { refreshDevice(true) },
                onRequestShizuku = {
                    val status = ShizukuBridge.status()
                    when {
                        status.startsWith("ready") -> refreshDevice(true)
                        ShizukuBridge.requestPermission() -> {
                            append("已请求 Shizuku 权限，请在弹窗中允许。")
                            lastLabel = "Shizuku 权限"
                            lastOutput = "已请求权限，请在弹窗中允许。"
                        }
                        else -> reportError("无法请求 Shizuku 权限：${shizukuSummary(status)}")
                    }
                },
                onModuleList = {
                    runCmd(
                        "KernelSU 模块列表",
                        "for d in /data/adb/modules/*; do echo \"== \$d\"; " +
                            "cat \"\$d/module.prop\" 2>/dev/null; " +
                            "[ -f \"\$d/disable\" ] && echo 'DISABLED'; done",
                        rootOnly = true,
                    )
                },
                onModuleLog = {
                    safeModule()?.let { m ->
                        runCmd(
                            "模块日志 $m",
                            "tail -100 /data/adb/modules/$m/data/log.log 2>/dev/null",
                            rootOnly = true,
                        )
                    }
                },
                onDisableModule = {
                    safeModule()?.let { m ->
                        askConfirm(
                            "停用模块",
                            "停用 $m 后需要重启设备才会生效，确定继续吗？",
                            "停用",
                        ) {
                            runCmd(
                                "停用模块 $m",
                                "touch /data/adb/modules/$m/disable; ls -l /data/adb/modules/$m",
                                rootOnly = true,
                            )
                        }
                    }
                },
                onEnableModule = {
                    safeModule()?.let { m ->
                        askConfirm(
                            "启用模块",
                            "启用 $m 后需要重启设备才会生效，确定继续吗？",
                            "启用",
                            danger = false,
                        ) {
                            runCmd(
                                "启用模块 $m",
                                "rm -f /data/adb/modules/$m/disable; ls -l /data/adb/modules/$m",
                                rootOnly = true,
                            )
                        }
                    }
                },
                onRootDetails = {
                    runTask("KernelSU / root 详情") {
                        if (!rootReady && !Shell.rootAvailable()) {
                            "[error] 需要 KernelSU root 权限"
                        } else {
                            Shell.run(
                                "id; su -v 2>/dev/null; getprop ro.product.model; " +
                                    "getprop ro.build.version.release; uname -a; " +
                                    "ls -ld /data/adb/modules /data/adb/ksud 2>/dev/null; " +
                                    "cat /proc/version",
                                true,
                            )
                        }
                    }
                },
                onBatteryDetails = {
                    runCmd(
                        "电池与旁路详情",
                        "dumpsys battery | head -40; echo '--- nodes ---'; " +
                            "for f in /sys/class/cms_class/game_bypass_charge_flag " +
                            "/sys/class/cms_class/disable_charge /sys/class/cms_class/keep_soc " +
                            "/sys/class/cms_class/keep_chg_soc /sys/class/vfcs_class/debug_force_bypass; " +
                            "do echo \"\$f=\$(cat \$f 2>/dev/null)\"; done; " +
                            "echo '--- props ---'; getprop | grep -E 'vivo.*bypass|vivo.*charge|persist.vivo.battery'; " +
                            "echo '--- secure ---'; settings get secure settings_battery_charge_director; " +
                            "settings get secure settings_battery_charge_director_game_cube; " +
                            "settings get secure smart_charge_upper_value",
                        rootOnly = true,
                    )
                },
            )

            1 -> BypassScreen(
                contentPadding = padding,
                scrollConnection = scrollConnection,
                loaded = bypassLoaded,
                enabled = rootReady,
                bypass = bypass,
                keepSocValue = keepSocValue,
                lastLabel = lastLabel,
                lastOutput = lastOutput,
                onToggle = { kind, on -> toggleBypass(kind, on) },
                onKeepSocChange = { keepSocValue = it },
                onKeepSocCommit = { commitKeepSoc() },
                onPersist = { on ->
                    if (on) {
                        askConfirm(
                            "启用持久化旁路",
                            "将写入 persist.vivo.* 属性并跨重启保留，可能持续影响系统充电策略。",
                            "启用",
                        ) { setPersistBypass(true) }
                    } else {
                        setPersistBypass(false)
                    }
                },
                onDirector = { on ->
                    if (on) {
                        askConfirm(
                            "开启系统直驱",
                            "将写入 secure 设置 settings_battery_charge_director_game_cube=1，可能改变系统充电行为。",
                            "开启",
                        ) { setDirector(true) }
                    } else {
                        setDirector(false)
                    }
                },
                onRefresh = { refreshBypass(true) },
                onDmesg = {
                    runCmd(
                        "旁路内核日志",
                        "dmesg | grep -E 'GAME_BYPASS|game_bypass|byps=' | tail -20",
                        rootOnly = true,
                    )
                },
            )

            2 -> SystemScreen(
                contentPadding = padding,
                scrollConnection = scrollConnection,
                loaded = systemLoaded,
                rootReady = rootReady,
                canAuto = rootReady || device.shizukuReady,
                system = system,
                lastLabel = lastLabel,
                lastOutput = lastOutput,
                onReboot = { reason ->
                    val label = if (reason.isEmpty()) "重启设备" else "重启到 $reason"
                    val extra = when (reason) {
                        "recovery" -> "设备将进入 Recovery 模式，可能需要手动重启回到系统。"
                        "bootloader" -> "设备将进入 Bootloader 模式，可能需要手动重启回到系统。"
                        else -> "设备会立即重启。"
                    }
                    askConfirm(label, "确定要$label 吗？$extra", "重启") {
                        runCmd(
                            label,
                            if (reason.isEmpty()) "reboot" else "reboot $reason",
                            rootOnly = true,
                        )
                    }
                },
                onShutdown = {
                    askConfirm("关机", "确定要关机吗？设备会立即断电。", "关机") {
                        runCmd("关机", "svc power shutdown", rootOnly = true)
                    }
                },
                onLock = { runCmd("立即锁屏", "input keyevent 26") },
                onWake = { runCmd("唤醒屏幕", "input keyevent 224") },
                onToggleCpu = {
                    val prev = system.governor
                    val next = if (system.governorIsPerformance) "schedutil" else "performance"
                    applySystemChange(
                        "CPU 调度器 → $next",
                        system.copy(governor = next),
                        { it.copy(governor = prev) },
                        "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; " +
                            "do echo $next > \$f; done; " +
                            "cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor",
                        rootOnly = true,
                    )
                },
                onAnimations = { on ->
                    val prev = system.animationsOff
                    applySystemChange(
                        if (on) "关闭系统动画" else "恢复系统动画",
                        system.copy(animationsOff = on),
                        { it.copy(animationsOff = prev) },
                        "settings put global window_animation_scale ${if (on) 0 else 1}; " +
                            "settings put global transition_animation_scale ${if (on) 0 else 1}; " +
                            "settings put global animator_duration_scale ${if (on) 0 else 1}",
                    )
                },
                onRefresh120 = { on ->
                    val prev = system.refresh120
                    applySystemChange(
                        if (on) "锁定 120Hz" else "刷新率自动",
                        system.copy(refresh120 = on),
                        { it.copy(refresh120 = prev) },
                        if (on) {
                            "settings put system peak_refresh_rate 120; " +
                                "settings put system min_refresh_rate 120"
                        } else {
                            "settings delete system peak_refresh_rate; " +
                                "settings delete system min_refresh_rate"
                        },
                    )
                },
                onWifi = { on ->
                    val prev = system.wifiOn
                    applySystemChange(
                        if (on) "开启 Wi-Fi" else "关闭 Wi-Fi",
                        system.copy(wifiOn = on),
                        { it.copy(wifiOn = prev) },
                        "svc wifi ${if (on) "enable" else "disable"}",
                    )
                },
                onData = { on ->
                    val prev = system.dataOn
                    applySystemChange(
                        if (on) "开启移动数据" else "关闭移动数据",
                        system.copy(dataOn = on),
                        { it.copy(dataOn = prev) },
                        "svc data ${if (on) "enable" else "disable"}",
                    )
                },
                onPrivateDns = { index ->
                    val prevMode = system.dnsMode
                    when (index) {
                        1 -> applySystemChange(
                            "私人 DNS → 自动",
                            system.copy(dnsMode = "opportunistic"),
                            { it.copy(dnsMode = prevMode) },
                            "settings put global private_dns_mode opportunistic",
                        )
                        2 -> Unit // 保持当前自定义主机名
                        else -> {
                            val apply = {
                                applySystemChange(
                                    "私人 DNS → 关闭",
                                    system.copy(dnsMode = "off"),
                                    { it.copy(dnsMode = prevMode) },
                                    "settings put global private_dns_mode off",
                                )
                            }
                            if (system.customDns) {
                                askConfirm(
                                    "关闭私人 DNS",
                                    "当前使用自定义主机名（${system.dnsMode}），改为关闭后该配置会被覆盖。",
                                    "关闭",
                                ) { apply() }
                            } else {
                                apply()
                            }
                        }
                    }
                },
                onCpuInfo = {
                    runCmd(
                        "CPU 频率与负载",
                        "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; " +
                            "do echo -n \"\$f=\"; cat \$f; done; cat /proc/loadavg",
                    )
                },
                onProcesses = { runCmd("进程列表", "ps -A -o PID,USER,NAME,ARGS | head -150") },
                onPorts = { runCmd("监听端口", "ss -tulpn") },
                onIpInfo = { runCmd("IP / 路由", "ip -brief addr; echo; ip route") },
                onKillBackground = {
                    askConfirm(
                        "结束后台进程",
                        "这会结束后台所有缓存进程，前台应用不受影响，但后台任务可能被中断。",
                        "结束进程",
                    ) {
                        runCmd("结束后台进程", "am kill-all")
                    }
                },
                onDoze = {
                    askConfirm(
                        "强制进入 Doze",
                        "设备会立即进入低电耗深度休眠，可能延迟闹钟、同步与网络。",
                        "进入 Doze",
                    ) {
                        runCmd("强制进入 Doze", "dumpsys deviceidle force-idle", rootOnly = true)
                    }
                },
                onConnectivity = { runCmd("网络状态", "dumpsys connectivity | head -100") },
                onWifiInfo = { runCmd("Wi-Fi 信息", "cmd wifi status; ip -brief addr show wlan0") },
            )

            3 -> AppsScreen(
                contentPadding = padding,
                scrollConnection = scrollConnection,
                pkg = pkg,
                onPkgChange = { pkg = it },
                lastLabel = lastLabel,
                lastOutput = lastOutput,
                onLaunch = {
                    safePackage()?.let { p ->
                        runCmd("启动 $p", "monkey -p $p -c android.intent.category.LAUNCHER 1")
                    }
                },
                onDetails = {
                    safePackage()?.let { p ->
                        runCmd("应用详情 $p", "dumpsys package $p | head -120")
                    }
                },
                onForceStop = {
                    safePackage()?.let { p ->
                        askConfirm("强制停止应用", "确定要强制停止 $p 吗？未保存的数据可能丢失。", "强制停止") {
                            runCmd("强制停止 $p", "am force-stop $p")
                        }
                    }
                },
                onClear = {
                    safePackage()?.let { p ->
                        askConfirm("清除应用数据", "这会删除 $p 的全部本地数据，且不可恢复。", "清除数据") {
                            runCmd("清除数据 $p", "pm clear $p")
                        }
                    }
                },
                onDisable = {
                    safePackage()?.let { p ->
                        askConfirm("停用应用", "停用 $p 后它将从桌面消失，可通过「启用应用」恢复。", "停用") {
                            runCmd("停用 $p", "pm disable-user --user 0 $p")
                        }
                    }
                },
                onEnable = {
                    safePackage()?.let { p -> runCmd("启用 $p", "pm enable $p") }
                },
                onUninstall = {
                    safePackage()?.let { p ->
                        askConfirm(
                            "卸载应用",
                            "将为当前用户卸载 $p，其本地数据一并移除且不可恢复。",
                            "卸载",
                        ) {
                            runCmd("卸载 $p", "pm uninstall --user 0 $p")
                        }
                    }
                },
                onListThirdParty = { runCmd("第三方应用列表", "pm list packages -3") },
                onListAll = { runCmd("全部应用列表", "pm list packages") },
            )

            else -> TerminalScreen(
                contentPadding = padding,
                scrollConnection = scrollConnection,
                command = command,
                onCommandChange = { command = it },
                execModeIndex = execModeIndex,
                onExecModeChange = { execModeIndex = it },
                log = log,
                lastLabel = lastLabel,
                lastOutput = lastOutput,
                onExecute = {
                    val cmd = command.trim()
                    if (cmd.isEmpty()) {
                        reportError("请输入要执行的命令")
                    } else {
                        when (ExecMode.entries[execModeIndex]) {
                            ExecMode.AUTO -> runCmd("自动执行", cmd)
                            ExecMode.ROOT -> runCmd("Root 执行", cmd, rootOnly = true)
                            ExecMode.SHIZUKU -> runShizuku("Shizuku 执行", cmd)
                            ExecMode.LOCAL -> runTask("本地 sh 执行") { Shell.run(cmd, false) }
                        }
                    }
                },
                onLogcat = { runCmd("Logcat 300", "logcat -d -t 300") },
                onDeviceInfo = {
                    runCmd(
                        "设备与 root 信息",
                        "id; su -v 2>/dev/null; getprop ro.product.model; " +
                            "getprop ro.build.version.release; uname -a; " +
                            "ls -ld /data/adb/modules /data/adb/ksud 2>/dev/null; cat /proc/version",
                    )
                },
                onClearLog = {
                    log = ""
                    lastLabel = ""
                    lastOutput = ""
                },
            )
        }
    }

    confirmRequest?.let { request ->
        WindowDialog(
            show = confirmVisible,
            title = request.title,
            summary = request.message,
            onDismissRequest = { confirmVisible = false },
            onDismissFinished = {
                if (!confirmVisible) confirmRequest = null
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "取消",
                    onClick = { confirmVisible = false },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = request.confirmLabel,
                    onClick = {
                        confirmVisible = false
                        request.onConfirm()
                    },
                    colors = if (request.danger) {
                        ButtonDefaults.textButtonColors(
                            color = MiuixTheme.colorScheme.error,
                            textColor = MiuixTheme.colorScheme.onError,
                        )
                    } else {
                        ButtonDefaults.textButtonColorsPrimary()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DeviceScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    device: DeviceSnapshot,
    module: String,
    onModuleChange: (String) -> Unit,
    lastLabel: String,
    lastOutput: String,
    onRefresh: () -> Unit,
    onRequestShizuku: () -> Unit,
    onModuleList: () -> Unit,
    onModuleLog: () -> Unit,
    onDisableModule: () -> Unit,
    onEnableModule: () -> Unit,
    onRootDetails: () -> Unit,
    onBatteryDetails: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(color = HeaderBlue),
                insideMargin = PaddingValues(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Devices,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = Color.White,
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.model,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text(
                            text = "Android ${device.android} · SDK ${device.sdk}",
                            fontSize = 13.sp,
                            color = HeaderSubText,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "内核 ${device.kernel}",
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = HeaderSubText,
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(
                        text = if (device.root) "KernelSU 已授权" else "KernelSU 未授权",
                        active = device.root,
                    )
                    StatusPill(
                        text = if (device.shizukuReady) "Shizuku 已就绪" else "Shizuku 未就绪",
                        active = device.shizukuReady,
                    )
                }
            }
        }

        item { SectionTitle("权限与服务") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "KernelSU root",
                    summary = if (device.root) {
                        "已授权 · uid=0，可执行 root 命令"
                    } else {
                        "未授权 · 点击重新检测（请在 KernelSU 弹窗中允许）"
                    },
                    onClick = onRefresh,
                )
                ArrowPreference(
                    title = "Shizuku",
                    summary = "${shizukuSummary(device.shizuku)} · 点击请求 / 刷新权限",
                    onClick = onRequestShizuku,
                )
            }
        }

        item { SectionTitle("电池") }
        item {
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
                    title = "KernelSU / root 详情",
                    summary = "id、su -v、/data/adb 与 /proc/version",
                    onClick = onRootDetails,
                )
                ArrowPreference(
                    title = "电池与旁路详情",
                    summary = "dumpsys battery、节点、vivo 属性与 settings",
                    onClick = onBatteryDetails,
                )
            }
        }

        item { RecentOutputSection(lastLabel, lastOutput) }
    }
}

@Composable
private fun BypassScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    loaded: Boolean,
    enabled: Boolean,
    bypass: BypassState,
    keepSocValue: Float,
    lastLabel: String,
    lastOutput: String,
    onToggle: (BypassKind, Boolean) -> Unit,
    onKeepSocChange: (Float) -> Unit,
    onKeepSocCommit: () -> Unit,
    onPersist: (Boolean) -> Unit,
    onDirector: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDmesg: () -> Unit,
) {
    val controlsEnabled = loaded && enabled
    val keepSocParsed = remember(bypass.keepSoc) { parseKeepSocValue(bypass.keepSoc) }
    val title = when {
        !loaded -> "旁路状态未读取"
        bypass.gameOn -> "旁路充电已开启"
        else -> "旁路充电未开启"
    }
    val subtitle = when {
        !loaded && enabled -> "正在读取旁路节点…"
        !loaded -> "需要 KernelSU root 权限"
        bypass.gameOn -> "由电源直接为设备供电"
        else -> "可在下方快捷控制中开启"
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(color = HeaderBlue),
                insideMargin = PaddingValues(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = Color.White,
                    )
                    Spacer(Modifier.size(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text(
                            text = subtitle,
                            fontSize = 13.sp,
                            color = HeaderSubText,
                        )
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                if (!loaded) {
                    Text(
                        text = if (enabled) {
                            "正在读取旁路节点，请稍候。"
                        } else {
                            "尚未读取旁路状态，请先授予 KernelSU root 权限后刷新。"
                        },
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatusPill("旁路 ${if (bypass.gameOn) "开" else "关"}", bypass.gameOn)
                            StatusPill("强制 ${if (bypass.debugForceOn) "开" else "关"}", bypass.debugForceOn)
                            StatusPill("停充 ${if (bypass.disableChargeOn) "开" else "关"}", bypass.disableChargeOn)
                        }
                        Text(
                            text = "keep_soc = ${bypass.keepSoc} · keep_chg_soc = ${bypass.keepChgSoc}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }

        item { SectionTitle("快捷控制") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = bypass.gameOn,
                    onCheckedChange = { on -> onToggle(BypassKind.GAME, on) },
                    title = "旁路充电",
                    summary = if (!loaded) {
                        "状态未读取"
                    } else {
                        "game_bypass_charge_flag · 使用电源直接供电"
                    },
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.debugForceOn,
                    onCheckedChange = { on -> onToggle(BypassKind.DEBUG_FORCE, on) },
                    title = "强制旁路",
                    summary = if (!loaded) "状态未读取" else "vfcs debug_force_bypass",
                    enabled = controlsEnabled,
                )
                SwitchPreference(
                    checked = bypass.disableChargeOn,
                    onCheckedChange = { on -> onToggle(BypassKind.DISABLE_CHARGE, on) },
                    title = "停止充电",
                    summary = if (!loaded) {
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
                        !loaded -> "状态未读取"
                        keepSocParsed == null -> "keep_soc 原始值：${bypass.keepSoc}（无法解析为 80–100）"
                        else -> "keep_soc = ${bypass.keepSoc} · smart_charge_upper_value"
                    },
                    valueText = "${keepSocValue.toInt()}%",
                    valueRange = 80f..100f,
                    steps = 3,
                    enabled = controlsEnabled && keepSocParsed != null,
                )
            }
        }

        item { SectionTitle("系统开关") }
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

        item { SectionTitle("诊断") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "重新读取 CMS / VFCS 状态",
                    summary = "读取所有旁路节点与当前值",
                    onClick = onRefresh,
                )
                ArrowPreference(
                    title = "查看旁路内核日志",
                    summary = "dmesg 最近 20 条旁路记录",
                    onClick = onDmesg,
                )
            }
        }

        item { RecentOutputSection(lastLabel, lastOutput) }
    }
}

@Composable
private fun SystemScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    loaded: Boolean,
    rootReady: Boolean,
    canAuto: Boolean,
    system: SystemState,
    lastLabel: String,
    lastOutput: String,
    onReboot: (String) -> Unit,
    onShutdown: () -> Unit,
    onLock: () -> Unit,
    onWake: () -> Unit,
    onToggleCpu: () -> Unit,
    onAnimations: (Boolean) -> Unit,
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

@Composable
private fun AppsScreen(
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
private fun TerminalScreen(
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

@Composable
private fun screenPadding(padding: PaddingValues): PaddingValues {
    val layoutDirection = LocalLayoutDirection.current
    return PaddingValues(
        start = padding.calculateStartPadding(layoutDirection) + 16.dp,
        end = padding.calculateEndPadding(layoutDirection) + 16.dp,
        top = padding.calculateTopPadding() + 8.dp,
        bottom = padding.calculateBottomPadding() + 16.dp,
    )
}

@Composable
private fun SectionTitle(text: String) {
    SmallTitle(
        text = text,
        insideMargin = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
    )
}

/** High-contrast blue used for page headers; white text on it is ≈6:1. */
private val HeaderBlue = Color(0xFF2C5FBF)
private val HeaderSubText = Color(0xFFEAF1FF)

@Composable
private fun StatusPill(text: String, active: Boolean) {
    val dark = isSystemInDarkTheme()
    val background = when {
        active && dark -> Color(0xFF9CC2FF)
        active -> Color(0xFF1B4AA8)
        dark -> Color(0xFF3A4150)
        else -> Color(0xFFE1E6EF)
    }
    val foreground = when {
        active && dark -> Color(0xFF0A254F)
        active -> Color.White
        dark -> Color(0xFFE3E8F2)
        else -> Color(0xFF2A3446)
    }
    Text(
        text = text,
        color = foreground,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RecentOutputSection(label: String, output: String) {
    val preview = remember(output) {
        val trimmed = output.trim()
        when {
            trimmed.isEmpty() -> "暂无输出，执行操作后会显示在这里。"
            else -> {
                val lines = trimmed.lines()
                val tail = if (lines.size > 8) lines.takeLast(8).joinToString("\n") else trimmed
                if (tail.length > 1200) "…" + tail.takeLast(1200) else tail
            }
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle("最近输出")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(16.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (label.isNotBlank()) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                SelectionContainer {
                    Text(
                        text = preview,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
    }
}
