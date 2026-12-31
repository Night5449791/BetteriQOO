package com.betteriqoo.manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ShizukuBridge.init(this)
        setContent {
            MiuixTheme(
                colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
            ) {
                BetterIqooApp()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ShizukuBridge.unbind()
    }
}

private fun runAuto(command: String, rootReady: Boolean): String {
    if (rootReady) return Shell.run(command, true)
    if (ShizukuBridge.isReady()) {
        ShizukuBridge.runShell(command)?.let { return it }
    }
    return Shell.run(command, false)
}

@Composable
private fun BetterIqooApp() {
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    var status by remember { mutableStateOf("checking device…") }
    var log by remember { mutableStateOf("") }
    var rootReady by remember { mutableStateOf(false) }
    var pkg by remember { mutableStateOf("com.vivo.gamecube") }
    var module by remember { mutableStateOf("QSC_Battery") }
    var command by remember { mutableStateOf("id; getprop ro.product.model; getprop ro.build.version.release") }
    val scope = rememberCoroutineScope()

    fun append(line: String) {
        log = (line + "\n" + log).take(24000)
    }

    fun runTask(label: String, block: () -> String) {
        append("▶ $label")
        scope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching(block).getOrElse { "[${it.javaClass.simpleName}] ${it.message}" }
            }
            append(out)
        }
    }

    fun runCmd(label: String, cmd: String, rootOnly: Boolean = false) {
        runTask(label) {
            if (rootOnly) {
                if (!rootReady && !Shell.rootAvailable()) {
                    "[error] root (KernelSU su) not available"
                } else {
                    Shell.run(cmd, true)
                }
            } else {
                runAuto(cmd, rootReady)
            }
        }
    }

    fun runShizuku(label: String, cmd: String) {
        runTask(label) {
            ShizukuBridge.runShell(cmd) ?: "[error] Shizuku not ready or no permission"
        }
    }

    fun safePackage(): String? {
        val value = pkg.trim()
        if (!value.matches(Regex("[A-Za-z0-9_.]+"))) {
            append("[error] invalid package name: $value")
            return null
        }
        return value
    }

    fun safeModule(): String? {
        val value = module.trim()
        if (!value.matches(Regex("[A-Za-z0-9_.-]+"))) {
            append("[error] invalid module id: $value")
            return null
        }
        return value
    }

    fun refreshStatus() {
        append("▶ refresh status")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val root = Shell.rootAvailable()
                val model = Shell.run("getprop ro.product.model", false).trim()
                val android = Shell.run("getprop ro.build.version.release", false).trim()
                val sdk = Shell.run("getprop ro.build.version.sdk", false).trim()
                val kernel = Shell.run("uname -r", false).trim()
                val bat = Shell.run(
                    "echo cap=\$(cat /sys/class/power_supply/battery/capacity 2>/dev/null); " +
                        "echo status=\$(cat /sys/class/power_supply/battery/status 2>/dev/null); " +
                        "echo cur=\$(cat /sys/class/power_supply/battery/current_now 2>/dev/null); " +
                        "echo temp=\$(cat /sys/class/power_supply/battery/temp 2>/dev/null)",
                    false,
                ).trim()
                val bypass = if (root) {
                    Shell.run(
                        "echo game_bypass=\$(cat /sys/class/cms_class/game_bypass_charge_flag 2>/dev/null); " +
                            "echo debug_force=\$(cat /sys/class/vfcs_class/debug_force_bypass 2>/dev/null); " +
                            "echo disable_charge=\$(cat /sys/class/cms_class/disable_charge 2>/dev/null); " +
                            "echo keep_soc=\$(cat /sys/class/cms_class/keep_soc 2>/dev/null)",
                        true,
                    ).trim()
                } else {
                    "root unavailable"
                }
                val shizuku = ShizukuBridge.status()
                root to (
                    "Device: $model  Android $android (SDK $sdk)\n" +
                        "Kernel: $kernel\n" +
                        "Root/KernelSU: ${if (root) "available (uid=0)" else "unavailable"}\n" +
                        "Shizuku: $shizuku\n" +
                        "Battery: ${bat.replace('\n', ' ')}\n" +
                        "Bypass: ${bypass.replace('\n', ' ')}"
                    )
            }
            rootReady = result.first
            status = result.second
            append(result.second)
        }
    }

    LaunchedEffect(Unit) { refreshStatus() }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = "Better iQOO",
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SectionCard("设备状态") {
                    Text(
                        text = status,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    ActionRow(
                        "刷新状态" to { refreshStatus() },
                        "Shizuku 请求权限" to {
                            ShizukuBridge.requestPermission()
                            append("Shizuku permission requested; check the Shizuku prompt.")
                        },
                    )
                    ActionRow(
                        "KernelSU / root 信息" to {
                            runTask("KernelSU/root info") {
                                Shell.run(
                                    "id; su -v 2>/dev/null; getprop ro.product.model; " +
                                        "getprop ro.build.version.release; uname -a; " +
                                        "ls -ld /data/adb/modules /data/adb/ksud 2>/dev/null; cat /proc/version",
                                    true,
                                )
                            }
                        },
                        "读取电池与旁路" to {
                            runTask("battery/bypass") {
                                Shell.run(
                                    "dumpsys battery | head -40; echo '--- nodes ---'; " +
                                        "for f in /sys/class/cms_class/game_bypass_charge_flag " +
                                        "/sys/class/cms_class/disable_charge /sys/class/cms_class/keep_soc " +
                                        "/sys/class/cms_class/keep_chg_soc /sys/class/vfcs_class/debug_force_bypass; " +
                                        "do echo \"\$f=\$(cat \$f 2>/dev/null)\"; done; " +
                                        "echo '--- props ---'; getprop | grep -E 'vivo.*bypass|vivo.*charge|persist.vivo.battery'; " +
                                        "echo '--- secure ---'; settings get secure settings_battery_charge_director; " +
                                        "settings get secure settings_battery_charge_director_game_cube; " +
                                        "settings get secure smart_charge_upper_value",
                                    true,
                                )
                            }
                        },
                    )
                }
            }

            item {
                SectionCard("旁路充电（vivo CMS / VFCS）") {
                    ActionRow(
                        "旁路 ON" to {
                            runCmd(
                                "旁路充电 ON",
                                "echo 1 > /sys/class/cms_class/game_bypass_charge_flag && " +
                                    "cat /sys/class/cms_class/game_bypass_charge_flag",
                                rootOnly = true,
                            )
                        },
                        "旁路 OFF" to {
                            runCmd(
                                "旁路充电 OFF",
                                "echo 0 > /sys/class/cms_class/game_bypass_charge_flag && " +
                                    "cat /sys/class/cms_class/game_bypass_charge_flag",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "强制旁路 ON" to {
                            runCmd(
                                "强制旁路 ON",
                                "echo 1 > /sys/class/vfcs_class/debug_force_bypass && " +
                                    "cat /sys/class/vfcs_class/debug_force_bypass",
                                rootOnly = true,
                            )
                        },
                        "强制旁路 OFF" to {
                            runCmd(
                                "强制旁路 OFF",
                                "echo 0 > /sys/class/vfcs_class/debug_force_bypass && " +
                                    "cat /sys/class/vfcs_class/debug_force_bypass",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "persist 开" to {
                            runCmd(
                                "vivo bypass persist ON",
                                "setprop persist.vivo.all_bypass_charge_support 1; " +
                                    "setprop persist.vivo.game_bypass_charge_support 1; " +
                                    "setprop persist.vivo.game_bypass_charge_flag 1; " +
                                    "getprop persist.vivo.game_bypass_charge_flag",
                                rootOnly = true,
                            )
                        },
                        "persist 关" to {
                            runCmd(
                                "vivo bypass persist OFF",
                                "setprop persist.vivo.game_bypass_charge_flag 0; " +
                                    "getprop persist.vivo.game_bypass_charge_flag",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "Settings 开关 ON" to {
                            runCmd(
                                "secure director ON",
                                "settings put secure settings_battery_charge_director_game_cube 1; " +
                                    "settings get secure settings_battery_charge_director_game_cube",
                                rootOnly = true,
                            )
                        },
                        "Settings 开关 OFF" to {
                            runCmd(
                                "secure director OFF",
                                "settings put secure settings_battery_charge_director_game_cube 0; " +
                                    "settings get secure settings_battery_charge_director_game_cube",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "keep_soc 80" to {
                            runCmd(
                                "keep_soc 80",
                                "echo 80 > /sys/class/cms_class/keep_soc; " +
                                    "settings put secure smart_charge_upper_value 80; " +
                                    "cat /sys/class/cms_class/keep_soc",
                                rootOnly = true,
                            )
                        },
                        "keep_soc 100" to {
                            runCmd(
                                "keep_soc 100",
                                "echo 100 > /sys/class/cms_class/keep_soc; " +
                                    "settings put secure smart_charge_upper_value 100; " +
                                    "cat /sys/class/cms_class/keep_soc",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "停充 ON" to {
                            runCmd(
                                "disable_charge ON",
                                "echo 1 > /sys/class/cms_class/disable_charge; " +
                                    "cat /sys/class/cms_class/disable_charge",
                                rootOnly = true,
                            )
                        },
                        "停充 OFF" to {
                            runCmd(
                                "disable_charge OFF",
                                "echo 0 > /sys/class/cms_class/disable_charge; " +
                                    "cat /sys/class/cms_class/disable_charge",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "读取 CMS 状态" to {
                            runCmd(
                                "CMS/VFCS status",
                                "echo game_bypass=\$(cat /sys/class/cms_class/game_bypass_charge_flag 2>/dev/null); " +
                                    "echo debug_force=\$(cat /sys/class/vfcs_class/debug_force_bypass 2>/dev/null); " +
                                    "echo disable_charge=\$(cat /sys/class/cms_class/disable_charge 2>/dev/null); " +
                                    "echo keep_soc=\$(cat /sys/class/cms_class/keep_soc 2>/dev/null); " +
                                    "echo keep_chg_soc=\$(cat /sys/class/cms_class/keep_chg_soc 2>/dev/null)",
                                rootOnly = true,
                            )
                        },
                        "dmesg 旁路日志" to {
                            runCmd(
                                "dmesg bypass",
                                "dmesg | grep -E 'GAME_BYPASS|game_bypass|byps=' | tail -20",
                                rootOnly = true,
                            )
                        },
                    )
                }
            }

            item {
                SectionCard("电源 / 性能 / 系统") {
                    ActionRow(
                        "重启" to { runCmd("reboot", "reboot", rootOnly = true) },
                        "Recovery" to { runCmd("reboot recovery", "reboot recovery", rootOnly = true) },
                        "Bootloader" to { runCmd("reboot bootloader", "reboot bootloader", rootOnly = true) },
                    )
                    ActionRow(
                        "关机" to { runCmd("power off", "svc power shutdown", rootOnly = true) },
                        "锁屏" to { runCmd("lock screen", "input keyevent 26") },
                        "亮屏" to { runCmd("wake screen", "input keyevent 224") },
                    )
                    ActionRow(
                        "CPU performance" to {
                            runCmd(
                                "CPU performance",
                                "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; " +
                                    "do echo performance > \$f; done; " +
                                    "cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor",
                                rootOnly = true,
                            )
                        },
                        "CPU schedutil" to {
                            runCmd(
                                "CPU schedutil",
                                "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; " +
                                    "do echo schedutil > \$f; done; " +
                                    "cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "动画关闭" to {
                            runCmd(
                                "animations off",
                                "settings put global window_animation_scale 0; " +
                                    "settings put global transition_animation_scale 0; " +
                                    "settings put global animator_duration_scale 0",
                            )
                        },
                        "动画恢复" to {
                            runCmd(
                                "animations on",
                                "settings put global window_animation_scale 1; " +
                                    "settings put global transition_animation_scale 1; " +
                                    "settings put global animator_duration_scale 1",
                            )
                        },
                    )
                    ActionRow(
                        "刷新率 120" to {
                            runCmd(
                                "refresh 120",
                                "settings put system peak_refresh_rate 120; " +
                                    "settings put system min_refresh_rate 120",
                            )
                        },
                        "刷新率自动" to {
                            runCmd(
                                "refresh auto",
                                "settings delete system peak_refresh_rate; " +
                                    "settings delete system min_refresh_rate",
                            )
                        },
                    )
                    ActionRow(
                        "杀后台" to { runCmd("am kill-all", "am kill-all") },
                        "Doze idle" to { runCmd("force idle", "dumpsys deviceidle force-idle", rootOnly = true) },
                    )
                    ActionRow(
                        "读取 CPU/频率" to {
                            runCmd(
                                "cpu info",
                                "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; " +
                                    "do echo -n \"\$f=\"; cat \$f; done; cat /proc/loadavg",
                            )
                        },
                        "读取系统设置" to {
                            runCmd(
                                "settings",
                                "echo window=\$(settings get global window_animation_scale); " +
                                    "echo peak=\$(settings get system peak_refresh_rate); " +
                                    "echo min=\$(settings get system min_refresh_rate)",
                            )
                        },
                    )
                }
            }

            item {
                SectionCard("应用管理（pm / am）") {
                    TextField(
                        value = pkg,
                        onValueChange = { pkg = it },
                        label = "package name",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    ActionRow(
                        "第三方包列表" to { runCmd("packages -3", "pm list packages -3") },
                        "应用详情" to {
                            safePackage()?.let { p ->
                                runCmd("dumpsys package $p", "dumpsys package $p | head -120")
                            }
                        },
                        "启动应用" to {
                            safePackage()?.let { p ->
                                runCmd("launch $p", "monkey -p $p -c android.intent.category.LAUNCHER 1")
                            }
                        },
                    )
                    ActionRow(
                        "强制停止" to {
                            safePackage()?.let { p -> runCmd("force-stop $p", "am force-stop $p") }
                        },
                        "清除数据" to {
                            safePackage()?.let { p -> runCmd("clear $p", "pm clear $p") }
                        },
                        "禁用" to {
                            safePackage()?.let { p ->
                                runCmd("disable $p", "pm disable-user --user 0 $p")
                            }
                        },
                    )
                    ActionRow(
                        "启用" to {
                            safePackage()?.let { p -> runCmd("enable $p", "pm enable $p") }
                        },
                        "卸载" to {
                            safePackage()?.let { p ->
                                runCmd("uninstall $p", "pm uninstall --user 0 $p")
                            }
                        },
                        "全部包" to { runCmd("packages all", "pm list packages") },
                    )
                }
            }

            item {
                SectionCard("进程 / 网络 / 连接") {
                    ActionRow(
                        "进程列表" to {
                            runCmd("processes", "ps -A -o PID,USER,NAME,ARGS | head -150")
                        },
                        "监听端口" to { runCmd("ss -tulpn", "ss -tulpn") },
                        "IP / 路由" to { runCmd("ip info", "ip -brief addr; echo; ip route") },
                    )
                    ActionRow(
                        "Wi-Fi ON" to { runCmd("wifi on", "svc wifi enable") },
                        "Wi-Fi OFF" to { runCmd("wifi off", "svc wifi disable") },
                        "数据 ON" to { runCmd("data on", "svc data enable") },
                    )
                    ActionRow(
                        "数据 OFF" to { runCmd("data off", "svc data disable") },
                        "私有DNS off" to { runCmd("private dns off", "settings put global private_dns_mode off") },
                        "私有DNS auto" to {
                            runCmd("private dns auto", "settings put global private_dns_mode opportunistic")
                        },
                    )
                    ActionRow(
                        "网络状态" to { runCmd("connectivity", "dumpsys connectivity | head -100") },
                        "Wi-Fi 信息" to { runCmd("wifi info", "cmd wifi status; ip -brief addr show wlan0") },
                    )
                }
            }

            item {
                SectionCard("KernelSU / 模块") {
                    TextField(
                        value = module,
                        onValueChange = { module = it },
                        label = "module id",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    ActionRow(
                        "模块列表" to {
                            runCmd(
                                "KernelSU modules",
                                "for d in /data/adb/modules/*; do echo \"== \$d\"; " +
                                    "cat \"\$d/module.prop\" 2>/dev/null; " +
                                    "[ -f \"\$d/disable\" ] && echo 'DISABLED'; done",
                                rootOnly = true,
                            )
                        },
                        "模块日志" to {
                            runCmd(
                                "QSC_Battery log",
                                "tail -100 /data/adb/modules/QSC_Battery/data/log.log 2>/dev/null",
                                rootOnly = true,
                            )
                        },
                    )
                    ActionRow(
                        "禁用模块" to {
                            safeModule()?.let { m ->
                                runCmd(
                                    "disable module $m",
                                    "touch /data/adb/modules/$m/disable; ls -l /data/adb/modules/$m",
                                    rootOnly = true,
                                )
                            }
                        },
                        "启用模块" to {
                            safeModule()?.let { m ->
                                runCmd(
                                    "enable module $m",
                                    "rm -f /data/adb/modules/$m/disable; ls -l /data/adb/modules/$m",
                                    rootOnly = true,
                                )
                            }
                        },
                    )
                }
            }

            item {
                SectionCard("终端 / Logcat") {
                    TextField(
                        value = command,
                        onValueChange = { command = it },
                        label = "shell command",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    ActionRow(
                        "Root 执行" to { runCmd("root shell", command, rootOnly = true) },
                        "Shizuku 执行" to { runShizuku("shizuku shell", command) },
                        "本地 sh" to { runTask("local sh") { Shell.run(command, false) } },
                    )
                    ActionRow(
                        "Logcat 300" to { runCmd("logcat", "logcat -d -t 300") },
                        "清空输出" to { log = "" },
                    )
                }
            }

            item {
                SectionCard("输出") {
                    SelectionContainer {
                        Text(
                            text = log.ifEmpty { "(no output yet)" },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            content()
        }
    }
}

@Composable
private fun ActionRow(vararg items: Pair<String, () -> Unit>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { (label, action) ->
            TextButton(
                text = label,
                onClick = action,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
