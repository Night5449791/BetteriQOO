package com.betteriqoo.manager

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.window.WindowDialog

private const val SUB_APPS = "apps"
private const val SUB_TERMINAL = "terminal"
private const val SUB_THEME = "theme"

@Composable
internal fun BetterIqooApp(
    resumeTick: Int,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
) {
    val tabs = remember {
        listOf(
            TabSpec("Home", "设备概览", Icons.Rounded.Home),
            TabSpec("Prop", "系统属性编辑", Icons.Rounded.List),
            TabSpec("System", "性能与网络", Icons.Rounded.Tune),
            TabSpec("呼吸灯", "iQOO Z10x 呼吸灯控制", Icons.Rounded.Lightbulb),
            TabSpec("Tweaking", "Qboost 与 MTK 调频", Icons.Rounded.Build),
            TabSpec("设置", "应用设置与工具", Icons.Rounded.Settings),
        )
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var subScreen by rememberSaveable { mutableStateOf<String?>(null) }
    val currentTab by rememberUpdatedState(selectedTab)
    val scrollBehavior = key(selectedTab, subScreen) { MiuixScrollBehavior(rememberTopAppBarState()) }
    val pagerState = rememberPagerState(initialPage = selectedTab, pageCount = { tabs.size })
    val pagerFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = PagerNavigationSpringSpec,
    )
    var backProgress by remember { mutableFloatStateOf(0f) }

    var device by remember { mutableStateOf(DeviceSnapshot()) }
    var bypass by remember { mutableStateOf(BypassState()) }
    var bypassLoaded by remember { mutableStateOf(false) }
    var keepSocValue by remember { mutableFloatStateOf(80f) }
    var system by remember { mutableStateOf(SystemState()) }
    var systemLoaded by remember { mutableStateOf(false) }
    var rootReady by remember { mutableStateOf(false) }
    var props by remember { mutableStateOf<List<PropEntry>>(emptyList()) }
    var propsLoaded by remember { mutableStateOf(false) }
    var propsLoading by remember { mutableStateOf(false) }
    var propsQuery by rememberSaveable { mutableStateOf("") }
    var propApplying by remember { mutableStateOf<String?>(null) }
    var cpuProbe by remember { mutableStateOf(CpuProbe()) }
    var cpuProbeLoaded by remember { mutableStateOf(false) }
    var cpuProbeLoading by remember { mutableStateOf(false) }
    var pkg by rememberSaveable { mutableStateOf("com.vivo.gamecube") }
    var command by rememberSaveable {
        mutableStateOf("id; getprop ro.product.model; getprop ro.build.version.release")
    }
    var execModeIndex by rememberSaveable { mutableIntStateOf(settings.defaultExecMode.ordinal) }
    var log by rememberSaveable { mutableStateOf("") }
    var lastLabel by rememberSaveable { mutableStateOf("") }
    var lastOutput by rememberSaveable { mutableStateOf("") }
    var busyCount by remember { mutableIntStateOf(0) }
    var confirmRequest by remember { mutableStateOf<ConfirmRequest?>(null) }
    var confirmVisible by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val opMutex = remember { Mutex() }
    val scope = rememberCoroutineScope()
    val latestSettings by rememberUpdatedState(settings)

    fun selectTab(index: Int) {
        if (index !in tabs.indices) return
        if (selectedTab == index && subScreen == null) return
        subScreen = null
        if (selectedTab != index) {
            selectedTab = index
            scope.launch { pagerState.animateScrollToPage(index) }
        }
    }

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

    fun refreshProps(showOutput: Boolean = false) {
        if (propsLoading) return
        propsLoading = true
        if (showOutput) {
            append("▶ 读取系统属性")
            lastLabel = "读取系统属性"
            lastOutput = "执行中…"
            busyCount += 1
        }
        val currentRoot = rootReady
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                opMutex.withLock {
                    runCatching { readProps(currentRoot) }.getOrNull()
                }
            }
            propsLoading = false
            if (list != null) {
                props = list
                propsLoaded = true
            }
            if (showOutput) {
                val text = if (list != null) {
                    "已读取 ${list.size} 条系统属性"
                } else {
                    "[error] 读取系统属性失败"
                }
                append(text)
                lastLabel = "读取系统属性"
                lastOutput = text.replace("[error] ", "")
                notify(text.removePrefix("[error] "))
                busyCount = (busyCount - 1).coerceAtLeast(0)
            }
        }
    }

    fun applyProp(key: String, value: String) {
        if (!key.matches(Regex("[A-Za-z0-9_.-]+"))) {
            reportError("无效属性名：$key")
            return
        }
        if (value.contains('\n') || value.contains('\r')) {
            reportError("属性值不能包含换行")
            return
        }
        val qKey = shellQuote(key)
        val qValue = shellQuote(value)
        val cmd = "setprop $qKey $qValue; echo __rc=\$?; getprop $qKey"
        propApplying = key
        runTask(
            label = "设置属性 $key",
            onDone = { out ->
                propApplying = null
                val lines = out.lines()
                val rcIndex = lines.indexOfFirst { it.startsWith("__rc=") }
                if (rcIndex >= 0) {
                    val rc = lines[rcIndex].removePrefix("__rc=").trim().toIntOrNull()
                    val readback = lines.drop(rcIndex + 1)
                        .firstOrNull { !it.startsWith("[exit ") }
                        ?.trim()
                        .orEmpty()
                    if (rc == 0 && readback == value) {
                        props = props.map { if (it.key == key) it.copy(value = value) else it }
                        propsLoaded = true
                        notify("已更新 $key")
                    } else {
                        val reason = lines.take(rcIndex)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() && !it.startsWith("[exit ") }
                            .joinToString(" ")
                        notify(
                            "设置失败：$key " +
                                reason.ifEmpty { "写入未生效（只读或权限不足）" },
                        )
                    }
                } else {
                    val hasError = lines.any { it.trim().startsWith("[error]") }
                    if (!hasError && out.isNotBlank()) {
                        notify("设置失败：$key ${lines.first().trim()}")
                    }
                }
            },
            block = {
                when (settings.defaultExecMode) {
                    ExecMode.AUTO -> execAuto(cmd, rootReady)
                    ExecMode.ROOT -> if (!rootReady && !Shell.rootAvailable()) {
                        "[error] 需要 KernelSU root 权限"
                    } else {
                        Shell.run(cmd, true)
                    }
                    ExecMode.SHIZUKU -> ShizukuBridge.runShell(cmd)
                        ?: "[error] Shizuku 未就绪或未授权"
                    ExecMode.LOCAL -> Shell.run(cmd, false)
                }
            },
        )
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

    fun applyBreath(updated: AppSettings) {
        val config = updated.toBreathConfig()
        val label = when (config.mode) {
            BreathMode.OFF -> "呼吸灯 → 关闭"
            BreathMode.CONSTANT -> "呼吸灯 → 常亮"
            BreathMode.BREATHING -> "呼吸灯 → 呼吸灯"
            BreathMode.DREAM -> "呼吸灯 → 七彩梦境"
        }
        runTask(
            label = label,
            block = {
                if (!rootReady && !Shell.rootAvailable()) {
                    "[error] 需要 KernelSU root 权限"
                } else {
                    Shell.run(BreathingLight.buildCommand(config), true)
                }
            },
            onDone = { out ->
                if (!out.contains("[error]") && !out.contains("[exit ")) {
                    onSettingsChange(updated)
                }
            },
        )
    }

    fun readBreathRegisters() {
        runTask("读取呼吸灯寄存器") {
            if (!rootReady && !Shell.rootAvailable()) {
                "[error] 需要 KernelSU root 权限"
            } else {
                Shell.run(BreathingLight.readRegistersCommand(), true)
            }
        }
    }

    fun readBreathPins() {
        runTask("读取呼吸灯引脚") {
            if (!rootReady && !Shell.rootAvailable()) {
                "[error] 需要 KernelSU root 权限"
            } else {
                Shell.run(BreathingLight.readPinsCommand(), true)
            }
        }
    }

    fun writeBreathRegister(addrText: String, valueText: String) {
        val addr = addrText.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
        val value = valueText.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
        if (addr == null || addr !in 0..0xFF) {
            reportError("无效寄存器地址：$addrText")
            return
        }
        if (value == null || value !in 0..0xFF) {
            reportError("无效寄存器值：$valueText")
            return
        }
        runTask("写寄存器 0x${BreathingLight.hex2(addr)}") {
            if (!rootReady && !Shell.rootAvailable()) {
                "[error] 需要 KernelSU root 权限"
            } else {
                Shell.run(BreathingLight.writeRegisterCommand(addr, value), true)
            }
        }
    }

    fun refreshCpuProbe(showOutput: Boolean = false) {
        if (cpuProbeLoading) return
        cpuProbeLoading = true
        if (showOutput) {
            append("▶ 探测 CPU 簇")
            lastLabel = "探测 CPU 簇"
            lastOutput = "执行中…"
            busyCount += 1
        }
        scope.launch {
            val probe = withContext(Dispatchers.IO) {
                opMutex.withLock {
                    runCatching {
                        if (!rootReady && !Shell.rootAvailable()) {
                            null
                        } else {
                            CpuTuning.parseProbe(Shell.run(CpuTuning.probeCommand(), true))
                        }
                    }.getOrNull()
                }
            }
            cpuProbeLoading = false
            if (probe != null) {
                cpuProbe = probe
                cpuProbeLoaded = true
                val cur = latestSettings
                if (cur.qboostRunning != probe.qboostRunning || cur.mtkRunning != probe.mtkRunning) {
                    onSettingsChange(
                        cur.copy(
                            qboostRunning = probe.qboostRunning,
                            mtkRunning = probe.mtkRunning,
                        ),
                    )
                }
                if (showOutput) {
                    val text = if (probe.clusters.isEmpty()) {
                        "未探测到可用的 cpufreq 频率表"
                    } else {
                        "HW=${probe.hardware.ifEmpty { "?" }} · ${probe.clusters.size} 簇 · PPM=${if (probe.hasPpm) "1" else "0"}"
                    }
                    append(text)
                    lastLabel = "探测 CPU 簇"
                    lastOutput = text
                    busyCount = (busyCount - 1).coerceAtLeast(0)
                }
            } else if (showOutput) {
                append("[error] 探测 CPU 簇失败")
                lastLabel = "探测 CPU 簇"
                lastOutput = "探测 CPU 簇失败（需要 KernelSU root 权限）"
                notify("探测 CPU 簇失败，请检查 root 权限")
                busyCount = (busyCount - 1).coerceAtLeast(0)
            }
        }
    }

    fun setQboost(enabled: Boolean, updated: AppSettings) {
        val label = if (enabled) "Qboost 调频 → 开启" else "Qboost 调频 → 关闭"
        runTask(
            label = label,
            block = {
                when {
                    !rootReady && !Shell.rootAvailable() -> "[error] 需要 KernelSU root 权限"
                    enabled && updated.qboostMin > updated.qboostMax ->
                        "[error] 最小百分比不能大于最大百分比"
                    enabled -> Shell.run(
                        CpuTuning.qboostStartCommand(updated.qboostMin, updated.qboostMax),
                        true,
                    )
                    else -> Shell.run(CpuTuning.qboostStopCommand(), true)
                }
            },
            onDone = { out ->
                if (!out.contains("[error]") && !out.contains("[exit ")) {
                    onSettingsChange(updated.copy(qboostRunning = enabled))
                }
            },
        )
    }

    fun setMtkFreq(enabled: Boolean, updated: AppSettings) {
        val label = if (enabled) "MTK 调频 → 开启" else "MTK 调频 → 关闭"
        val selection = CpuTuning.parseSelection(updated.mtkFreqSelection)
        val targets = if (enabled) {
            cpuProbe.clusters.map { cluster ->
                val pair = selection[cluster.index]
                val min = CpuTuning.nearestFreq(cluster.freqs, pair?.first ?: cluster.minFreq)
                val max = CpuTuning.nearestFreq(cluster.freqs, pair?.second ?: cluster.maxFreq)
                MtkFreqTarget(cluster.index, cluster.path, min, max)
            }
        } else {
            emptyList()
        }
        runTask(
            label = label,
            block = {
                when {
                    !rootReady && !Shell.rootAvailable() -> "[error] 需要 KernelSU root 权限"
                    enabled && cpuProbe.clusters.isEmpty() -> "[error] 未探测到可用的 CPU 簇"
                    enabled && targets.any { it.minFreq > it.maxFreq } ->
                        "[error] 存在最小频率大于最大频率的簇"
                    enabled -> Shell.run(CpuTuning.mtkStartCommand(targets), true)
                    else -> Shell.run(CpuTuning.mtkStopCommand(), true)
                }
            },
            onDone = { out ->
                if (!out.contains("[error]") && !out.contains("[exit ")) {
                    onSettingsChange(updated.copy(mtkRunning = enabled))
                }
            },
        )
    }

    fun applyPerfTool(tool: PerfTool, on: Boolean) {
        runTask(
            label = if (on) "开启${tool.label}" else "关闭${tool.label}",
            block = { execAuto(PerfTweaks.buildScript(tool, on), rootReady) },
            onDone = { out ->
                if (!out.contains("[error]") && !out.contains("[exit ")) {
                    onSettingsChange(
                        when (tool) {
                            PerfTool.HWUI_ACCEL -> latestSettings.copy(hwuiAccel = on)
                            PerfTool.HIGH_TEMP_BRIGHTNESS -> latestSettings.copy(highTempBrightness = on)
                            PerfTool.GPU_FULL -> latestSettings.copy(gpuFull = on)
                        },
                    )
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

    fun requestShizuku() {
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
    }

    LaunchedEffect(Unit) { refreshDevice(showOutput = false) }

    LaunchedEffect(settings.defaultExecMode) { execModeIndex = settings.defaultExecMode.ordinal }

    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            0 -> if (!bypassLoaded) refreshDevice(showOutput = false)
            1 -> if (!propsLoaded) refreshProps(showOutput = false)
            2 -> {
                if (!bypassLoaded) refreshDevice(showOutput = false)
                refreshSystem(showOutput = false)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (page != selectedTab) selectedTab = page
        }
    }

    LaunchedEffect(resumeTick) {
        if (resumeTick > 1) {
            refreshDevice(false)
            when (selectedTab) {
                1 -> refreshProps(false)
                2 -> refreshSystem(false)
            }
        }
    }

    DisposableEffect(Unit) {
        ShizukuBridge.onPermissionResult = {
            scope.launch {
                refreshDevice(false)
                when (currentTab) {
                    1 -> refreshProps(false)
                    2 -> refreshSystem(false)
                }
            }
        }
        onDispose { ShizukuBridge.onPermissionResult = null }
    }

    val glassBars = settings.enableBlur && isRuntimeShaderSupported()
    val blurBackdrop = rememberBlurBackdrop(glassBars)
    val activeBypassCount = listOf(
        bypass.gameOn,
        bypass.debugForceOn,
        bypass.disableChargeOn,
        bypass.persistOn,
        bypass.directorOn,
    ).count { it }

    if (subScreen != null) {
        if (settings.swipeDismiss) {
            PredictiveBackHandler(enabled = true) { progress ->
                try {
                    progress.collect { event ->
                        backProgress = event.progress.coerceIn(0f, 1f)
                    }
                    backProgress = 0f
                    subScreen = null
                } catch (e: CancellationException) {
                    backProgress = 0f
                    throw e
                }
            }
        } else {
            BackHandler(enabled = true) { subScreen = null }
        }
    }

    val tab = tabs[selectedTab]
    val barTitle = when (subScreen) {
        SUB_APPS -> "应用管理"
        SUB_TERMINAL -> "终端"
        SUB_THEME -> "主题"
        else -> if (selectedTab == 0) "Better iQOO" else tab.label
    }
    val barSubtitle = when (subScreen) {
        SUB_APPS -> "启动、停用、卸载与包信息"
        SUB_TERMINAL -> "Shell 命令与 Logcat"
        SUB_THEME -> "Miuix 配色与外观"
        else -> tab.subtitle
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            if (glassBars) {
                GlassTopAppBar(
                    title = barTitle,
                    largeTitle = barTitle,
                    subtitle = barSubtitle,
                    scrollBehavior = scrollBehavior,
                    backdrop = blurBackdrop,
                    progressiveBlur = true,
                    navigationIcon = {
                        if (subScreen != null) {
                            GlassIconButton(
                                onClick = { subScreen = null },
                                modifier = Modifier.padding(start = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    },
                    actions = {
                        if (busyCount > 0) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .semantics { contentDescription = "正在执行" },
                                size = 18.dp,
                            )
                        }
                        if (subScreen == null && (selectedTab == 0 || selectedTab == 1 || selectedTab == 2 || selectedTab == 5)) {
                            GlassIconButton(
                                onClick = {
                                    if (busyCount == 0 && !propsLoading) {
                                        when (selectedTab) {
                                            0 -> refreshDevice(true)
                                            1 -> refreshProps(true)
                                            2 -> refreshSystem(true)
                                            else -> refreshDevice(true)
                                        }
                                    }
                                },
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
            } else {
                TopAppBar(
                    title = barTitle,
                    largeTitle = barTitle,
                    subtitle = barSubtitle,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        if (subScreen != null) {
                            IconButton(
                                onClick = { subScreen = null },
                                modifier = Modifier.padding(start = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回",
                                    tint = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    },
                    actions = {
                        if (busyCount > 0) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .semantics { contentDescription = "正在执行" },
                                size = 18.dp,
                            )
                        }
                        if (subScreen == null && (selectedTab == 0 || selectedTab == 1 || selectedTab == 2 || selectedTab == 5)) {
                            IconButton(
                                onClick = {
                                    when (selectedTab) {
                                        0 -> refreshDevice(true)
                                        1 -> refreshProps(true)
                                        2 -> refreshSystem(true)
                                        else -> refreshDevice(true)
                                    }
                                },
                                enabled = busyCount == 0 && !propsLoading,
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
            }
        },
        bottomBar = {
            if (subScreen == null) {
                val badge: (@Composable () -> Unit)? = if (settings.navigationBadge && activeBypassCount > 0) {
                    {
                        Badge {
                            Text(text = activeBypassCount.toString())
                        }
                    }
                } else {
                    null
                }
                if (settings.floatingBottomBar) {
                    FloatingPillNavigationBar(
                        tabs = tabs,
                        selectedTab = selectedTab,
                        onSelect = { selectTab(it) },
                        badge = badge,
                    )
                } else if (glassBars) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        GlassNavigationBar(
                            items = tabs.mapIndexed { index, item ->
                                GlassNavigationItem(
                                    icon = item.icon,
                                    label = item.label,
                                    badge = if (index == 0) badge else null,
                                )
                            },
                            selectedIndex = selectedTab,
                            onSelect = { selectTab(it) },
                            backdrop = blurBackdrop,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 24.dp)
                                .widthIn(max = 400.dp),
                        )
                    }
                } else {
                    NavigationBar {
                        tabs.forEachIndexed { index, item ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectTab(index) },
                                icon = item.icon,
                                label = item.label,
                                badge = if (index == 0) badge else null,
                            )
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val scrollConnection = scrollBehavior.nestedScrollConnection
        val crossAxisPager = settings.pagerMode == PagerInterceptionMode.CrossAxis
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = if (subScreen != null) backProgress * size.width * 0.4f else 0f
                    },
            ) {
                if (subScreen != null) {
                    when (subScreen) {
            SUB_APPS -> AppsScreen(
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
                        askConfirm(
                            "强制停止应用",
                            "确定要强制停止 $p 吗？未保存的数据可能丢失。",
                            "强制停止",
                        ) {
                            runCmd("强制停止 $p", "am force-stop $p")
                        }
                    }
                },
                onClear = {
                    safePackage()?.let { p ->
                        askConfirm(
                            "清除应用数据",
                            "这会删除 $p 的全部本地数据，且不可恢复。",
                            "清除数据",
                        ) {
                            runCmd("清除数据 $p", "pm clear $p")
                        }
                    }
                },
                onDisable = {
                    safePackage()?.let { p ->
                        askConfirm(
                            "停用应用",
                            "停用 $p 后它将从桌面消失，可通过「启用应用」恢复。",
                            "停用",
                        ) {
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

            SUB_TERMINAL -> TerminalScreen(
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
                            "getprop ro.build.version.release; uname -a; cat /proc/version",
                    )
                },
                onClearLog = {
                    log = ""
                    lastLabel = ""
                    lastOutput = ""
                },
            )

            SUB_THEME -> ThemeScreen(
                contentPadding = padding,
                scrollConnection = scrollConnection,
                settings = settings,
                onSettingsChange = onSettingsChange,
            )
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .pagerGestureOverride(
                                pagerState = pagerState,
                                flingBehavior = pagerFlingBehavior,
                                mode = settings.pagerMode,
                                enabled = true,
                            ),
                        userScrollEnabled = !crossAxisPager,
                        flingBehavior = pagerFlingBehavior,
                        pageNestedScrollConnection = if (crossAxisPager) {
                            PagerGestureNestedScrollConnection
                        } else {
                            PagerDefaults.pageNestedScrollConnection(
                                state = pagerState,
                                orientation = Orientation.Horizontal,
                            )
                        },
                        overscrollEffect = null,
                        beyondViewportPageCount = 1,
                    ) { page ->
                        when (page) {
                0 -> HomeScreen(
                    contentPadding = padding,
                    scrollConnection = scrollConnection,
                    device = device,
                )

                1 -> PropScreen(
                    contentPadding = padding,
                    scrollConnection = scrollConnection,
                    props = props,
                    loaded = propsLoaded,
                    loading = propsLoading,
                    query = propsQuery,
                    onQueryChange = { propsQuery = it },
                    applyingKey = propApplying,
                    onRefresh = { refreshProps(true) },
                    onSetProp = { key, value -> applyProp(key, value) },
                )

                2 -> SystemScreen(
                    contentPadding = padding,
                    scrollConnection = scrollConnection,
                    loaded = systemLoaded,
                    rootReady = rootReady,
                    canAuto = rootReady || device.shizukuReady,
                    system = system,
                    bypass = bypass,
                    bypassLoaded = bypassLoaded,
                    keepSocValue = keepSocValue,
                    onToggleBypass = { kind, on -> toggleBypass(kind, on) },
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
                    lastLabel = lastLabel,
                    lastOutput = lastOutput,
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
                    hwuiAccel = settings.hwuiAccel,
                    onHwuiAccel = { on -> applyPerfTool(PerfTool.HWUI_ACCEL, on) },
                    highTempBrightness = settings.highTempBrightness,
                    onHighTempBrightness = { on -> applyPerfTool(PerfTool.HIGH_TEMP_BRIGHTNESS, on) },
                    gpuFull = settings.gpuFull,
                    onGpuFull = { on -> applyPerfTool(PerfTool.GPU_FULL, on) },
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
                    onProcesses = {
                        runCmd("进程列表", "ps -A -o PID,USER,NAME,ARGS | head -150")
                    },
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
                    onConnectivity = {
                        runCmd("网络状态", "dumpsys connectivity | head -100")
                    },
                    onWifiInfo = {
                        runCmd("Wi-Fi 信息", "cmd wifi status; ip -brief addr show wlan0")
                    },
                )

                3 -> BreathScreen(
                    contentPadding = padding,
                    scrollConnection = scrollConnection,
                    settings = settings,
                    breathSupported = BreathingLight.isSupportedDevice(),
                    rootReady = rootReady,
                    lastLabel = lastLabel,
                    lastOutput = lastOutput,
                    onApply = { updated -> applyBreath(updated) },
                    onReadRegisters = { readBreathRegisters() },
                    onReadPins = { readBreathPins() },
                    onWriteRegister = { addr, value -> writeBreathRegister(addr, value) },
                )

                4 -> TweakingScreen(
                    contentPadding = padding,
                    scrollConnection = scrollConnection,
                    settings = settings,
                    rootReady = rootReady,
                    probe = cpuProbe,
                    probeLoaded = cpuProbeLoaded,
                    probeLoading = cpuProbeLoading,
                    lastLabel = lastLabel,
                    lastOutput = lastOutput,
                    onSettingsChange = onSettingsChange,
                    onRefreshProbe = { refreshCpuProbe(true) },
                    onSetQboost = { enabled, updated -> setQboost(enabled, updated) },
                    onSetMtk = { enabled, updated -> setMtkFreq(enabled, updated) },
                )

                else -> SettingsScreen(
                    contentPadding = padding,
                    scrollConnection = scrollConnection,
                    device = device,
                    settings = settings,
                    onSettingsChange = onSettingsChange,
                    onRefreshDevice = { refreshDevice(true) },
                    onRequestShizuku = { requestShizuku() },
                    onOpenTheme = { subScreen = SUB_THEME },
                    onOpenApps = { subScreen = SUB_APPS },
                    onOpenTerminal = { subScreen = SUB_TERMINAL },
                    onClearLog = {
                        log = ""
                        lastLabel = ""
                        lastOutput = ""
                    },
                )
                        }
                    }
                }
            }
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
private fun FloatingPillNavigationBar(
    tabs: List<TabSpec>,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    badge: (@Composable () -> Unit)?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .shadow(8.dp, RoundedCornerShape(30.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(30.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, item ->
                val selected = selectedTab == index
                val tint = if (selected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                }
                val compact = tabs.size > 5
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelect(index) },
                        )
                        .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BadgedBox(badge = { if (index == 0) badge?.invoke() }) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        text = item.label,
                        fontSize = if (compact) 10.sp else 11.sp,
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
