package com.betteriqoo.manager

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        ShizukuBridge.init(this)
        setContent {
            var settings by remember { mutableStateOf(AppSettingsStore.load(this)) }
            val systemDark = isSystemInDarkTheme()
            val dark = settings.resolveDark(systemDark)
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            val seed = rememberSeedColor(settings)
            val controller = rememberThemeController(settings, dark, seed)
            val systemDensity = LocalDensity.current
            val scaledDensity = remember(systemDensity, settings.pageScale) {
                Density(
                    density = systemDensity.density * settings.pageScale.coerceIn(0.8f, 1.1f),
                    fontScale = systemDensity.fontScale,
                )
            }
            MiuixTheme(controller = controller) {
                val baseColors = MiuixTheme.colorScheme
                val pureBlack = settings.pureBlack && dark
                val colors = remember(baseColors, pureBlack) {
                    if (pureBlack) baseColors.withPureBlackBackground() else baseColors
                }
                MiuixTheme(colors = colors) {
                    CompositionLocalProvider(LocalDensity provides scaledDensity) {
                        BetterIqooApp(
                            resumeTick = resumeTick,
                            settings = settings,
                            onSettingsChange = { updated ->
                                settings = updated
                                AppSettingsStore.save(this, updated)
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick += 1
    }

    override fun onDestroy() {
        super.onDestroy()
        ShizukuBridge.unbind()
    }
}

internal fun execAuto(command: String, rootReady: Boolean): String {
    if (rootReady) return Shell.run(command, true)
    if (ShizukuBridge.isReady()) {
        ShizukuBridge.runShell(command)?.let { return it }
    }
    return Shell.run(command, false)
}

internal enum class BypassKind(val node: String) {
    GAME("/sys/class/cms_class/game_bypass_charge_flag"),
    DEBUG_FORCE("/sys/class/vfcs_class/debug_force_bypass"),
    DISABLE_CHARGE("/sys/class/cms_class/disable_charge"),
}

internal enum class ExecMode(val label: String) {
    AUTO("自动"),
    ROOT("Root"),
    SHIZUKU("Shizuku"),
    LOCAL("本地"),
}

internal data class BypassState(
    val game: String = "—",
    val debugForce: String = "—",
    val disableCharge: String = "—",
    val keepSoc: String = "—",
    val keepChgSoc: String = "—",
    val persistOn: Boolean = false,
    val directorOn: Boolean = false,
) {
    val gameOn: Boolean get() = game.trim() == "1"
    val debugForceOn: Boolean get() = debugForce.trim() == "1"
    val disableChargeOn: Boolean get() = disableCharge.trim() == "1"

    fun with(kind: BypassKind, on: Boolean): BypassState {
        val value = if (on) "1" else "0"
        return when (kind) {
            BypassKind.GAME -> copy(game = value)
            BypassKind.DEBUG_FORCE -> copy(debugForce = value)
            BypassKind.DISABLE_CHARGE -> copy(disableCharge = value)
        }
    }

    fun summaryText(): String = buildString {
        appendLine("game_bypass_charge_flag = $game")
        appendLine("debug_force_bypass = $debugForce")
        appendLine("disable_charge = $disableCharge")
        appendLine("keep_soc = $keepSoc")
        appendLine("keep_chg_soc = $keepChgSoc")
        appendLine("持久化旁路 = ${if (persistOn) 1 else 0}")
        append("系统直驱开关 = ${if (directorOn) 1 else 0}")
    }
}

internal data class SystemState(
    val animationsOff: Boolean = false,
    val refresh120: Boolean = false,
    val wifiOn: Boolean = false,
    val dataOn: Boolean = false,
    val dnsMode: String = "off",
    val governor: String = "—",
) {
    val customDns: Boolean
        get() = dnsMode.isNotBlank() && dnsMode != "off" && dnsMode != "opportunistic"
    val privateDnsIndex: Int
        get() = when {
            customDns -> 2
            dnsMode == "opportunistic" -> 1
            else -> 0
        }
    val privateDnsItems: List<String>
        get() = buildList {
            add("关闭 (off)")
            add("自动 (opportunistic)")
            if (customDns) add("保持当前 (${dnsMode})")
        }
    val governorIsPerformance: Boolean get() = governor.trim() == "performance"

    internal fun dnsText(): String = when {
        dnsMode == "opportunistic" -> "自动"
        customDns -> "自定义 ($dnsMode)"
        else -> "关闭"
    }

    fun summaryText(): String = buildString {
        appendLine("系统动画：${if (animationsOff) "已关闭" else "已开启"}")
        appendLine("刷新率：${if (refresh120) "锁定 120Hz" else "自动"}")
        appendLine("Wi-Fi：${if (wifiOn) "开启" else "关闭"}")
        appendLine("移动数据：${if (dataOn) "开启" else "关闭"}")
        appendLine("私人 DNS：${dnsText()}")
        append("CPU 调度器：$governor")
    }
}

internal data class DeviceSnapshot(
    val model: String = "—",
    val android: String = "—",
    val sdk: String = "—",
    val kernel: String = "—",
    val root: Boolean = false,
    val shizuku: String = "—",
    val batteryCapacity: String = "—",
    val batteryStatus: String = "—",
    val batteryCurrent: String = "—",
    val batteryTemp: String = "—",
    val bypass: BypassState? = null,
) {
    val shizukuReady: Boolean get() = shizuku.startsWith("ready")

    fun summaryText(): String = buildString {
        appendLine("机型：$model")
        appendLine("系统：Android $android (SDK $sdk)")
        appendLine("内核：$kernel")
        appendLine("KernelSU/root：${if (root) "已授权 (uid=0)" else "未授权"}")
        appendLine("Shizuku：$shizuku")
        appendLine("电池：电量 $batteryCapacity · 状态 $batteryStatus · 电流 $batteryCurrent · 温度 $batteryTemp")
        bypass?.let { appendLine("旁路：${it.summaryText().replace('\n', ' ')}") }
    }
}

internal data class ConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val danger: Boolean = true,
    val onConfirm: () -> Unit,
)

internal data class TabSpec(
    val label: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

internal fun parseKv(text: String): Map<String, String> {
    val map = LinkedHashMap<String, String>()
    text.lineSequence().forEach { line ->
        val index = line.indexOf('=')
        if (index > 0) {
            val key = line.substring(0, index).trim()
            if (key.matches(Regex("[A-Za-z0-9_]+"))) {
                map[key] = line.substring(index + 1).trim()
            }
        }
    }
    return map
}

internal fun String?.orDash(): String =
    this?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: "—"

internal fun readBypassCommand(): String =
    "echo game=\$(cat /sys/class/cms_class/game_bypass_charge_flag 2>/dev/null); " +
        "echo debug=\$(cat /sys/class/vfcs_class/debug_force_bypass 2>/dev/null); " +
        "echo disable=\$(cat /sys/class/cms_class/disable_charge 2>/dev/null); " +
        "echo keep=\$(cat /sys/class/cms_class/keep_soc 2>/dev/null); " +
        "echo keepchg=\$(cat /sys/class/cms_class/keep_chg_soc 2>/dev/null); " +
        "echo persistflag=\$(getprop persist.vivo.game_bypass_charge_flag); " +
        "echo persistsupport=\$(getprop persist.vivo.game_bypass_charge_support); " +
        "echo allsupport=\$(getprop persist.vivo.all_bypass_charge_support); " +
        "echo director=\$(settings get secure settings_battery_charge_director_game_cube)"

internal fun parseBypass(text: String): BypassState? {
    RustCore.parseBypass(text)?.takeIf { it.size == 7 }?.let { parts ->
        return BypassState(
            game = parts[0],
            debugForce = parts[1],
            disableCharge = parts[2],
            keepSoc = parts[3],
            keepChgSoc = parts[4],
            persistOn = parts[5] == "1",
            directorOn = parts[6] == "1",
        )
    }
    val kv = parseKv(text)
    val game = kv["game"]?.trim().orEmpty()
    val debug = kv["debug"]?.trim().orEmpty()
    val disable = kv["disable"]?.trim().orEmpty()
    if (game.isEmpty() || debug.isEmpty() || disable.isEmpty()) return null
    return BypassState(
        game = game,
        debugForce = debug,
        disableCharge = disable,
        keepSoc = kv["keep"].orDash(),
        keepChgSoc = kv["keepchg"].orDash(),
        persistOn = kv["persistflag"].orEmpty().trim() == "1" &&
            kv["persistsupport"].orEmpty().trim() == "1" &&
            kv["allsupport"].orEmpty().trim() == "1",
        directorOn = kv["director"].orEmpty().trim() == "1",
    )
}

/** Extracts the 80–100 charge limit from plain values or composite `vote:80,6:80,` output. */
internal fun parseKeepSocValue(raw: String): Float? =
    RustCore.parseKeepSoc(raw)
        ?: Regex("\\d{2,3}").find(raw)?.value?.toFloatOrNull()?.coerceIn(80f, 100f)

internal fun loadBypass(): BypassState? {
    val out = Shell.run(readBypassCommand(), true)
    return parseBypass(out)
}

internal fun formatTemp(raw: String?): String {
    val value = raw?.trim()?.toDoubleOrNull() ?: return "—"
    return String.format(Locale.US, "%.1f°C", value / 10.0)
}

internal fun formatCurrent(raw: String?): String {
    val value = raw?.trim()?.toDoubleOrNull() ?: return "—"
    return String.format(Locale.US, "%.0f mA", value / 1000.0)
}

internal fun readDeviceSnapshot(): DeviceSnapshot {
    val root = Shell.rootAvailable()
    // Battery sysfs nodes are SELinux-denied to the app domain, so use root/Shizuku when available.
    val basic = execAuto(
        "echo model=\$(getprop ro.product.model); " +
            "echo android=\$(getprop ro.build.version.release); " +
            "echo sdk=\$(getprop ro.build.version.sdk); " +
            "echo kernel=\$(uname -r); " +
            "echo cap=\$(cat /sys/class/power_supply/battery/capacity 2>/dev/null); " +
            "echo status=\$(cat /sys/class/power_supply/battery/status 2>/dev/null); " +
            "echo current=\$(cat /sys/class/power_supply/battery/current_now 2>/dev/null); " +
            "echo temp=\$(cat /sys/class/power_supply/battery/temp 2>/dev/null)",
        root,
    )
    val kv = parseKv(basic)
    val bypass = if (root) loadBypass() else null
    return DeviceSnapshot(
        model = kv["model"].orDash(),
        android = kv["android"].orDash(),
        sdk = kv["sdk"].orDash(),
        kernel = kv["kernel"].orDash(),
        root = root,
        shizuku = ShizukuBridge.status(),
        batteryCapacity = kv["cap"].orDash().let { if (it == "—") it else "$it%" },
        batteryStatus = kv["status"].orDash(),
        batteryCurrent = formatCurrent(kv["current"]),
        batteryTemp = formatTemp(kv["temp"]),
        bypass = bypass,
    )
}

internal fun readSystemState(rootReady: Boolean): SystemState? {
    val command =
        "echo anim=\$(settings get global window_animation_scale); " +
            "echo trans=\$(settings get global transition_animation_scale); " +
            "echo animator=\$(settings get global animator_duration_scale); " +
            "echo peak=\$(settings get system peak_refresh_rate); " +
            "echo min=\$(settings get system min_refresh_rate); " +
            "echo wifi=\$(settings get global wifi_on); " +
            "echo data=\$(settings get global mobile_data); " +
            "echo dns=\$(settings get global private_dns_mode); " +
            "echo gov=\$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor 2>/dev/null)"
    val kv = parseKv(execAuto(command, rootReady))
    val anim = kv["anim"].orEmpty().trim()
    val wifi = kv["wifi"].orEmpty().trim()
    val dnsRaw = kv["dns"].orEmpty().trim()
    if (anim.isEmpty() || wifi.isEmpty() || dnsRaw.isEmpty()) return null
    val dns = if (dnsRaw == "null") "off" else dnsRaw
    val trans = kv["trans"].orEmpty().trim()
    val animator = kv["animator"].orEmpty().trim()
    return SystemState(
        animationsOff = listOf(anim, trans, animator).all { it == "0" || it == "0.0" || it == "0.00" },
        refresh120 = (kv["peak"]?.toFloatOrNull() ?: 0f) >= 120f &&
            (kv["min"]?.toFloatOrNull() ?: 0f) >= 120f,
        wifiOn = wifi == "1",
        dataOn = kv["data"].orEmpty().trim() == "1",
        dnsMode = dns,
        governor = kv["gov"].orDash(),
    )
}

internal fun shizukuSummary(status: String): String = when {
    status.startsWith("ready") -> "已就绪（$status）"
    status.startsWith("permission required") -> "需要授权 · 点击请求权限"
    status == "not running" -> "服务未运行 · 请先启动 Shizuku"
    else -> status
}
