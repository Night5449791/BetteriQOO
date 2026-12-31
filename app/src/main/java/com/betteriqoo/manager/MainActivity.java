package com.betteriqoo.manager;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Better iQOO: local device management front-end.
 * Root via KernelSU su; shell fallback via Shizuku UserService.
 */
public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#0E1116");
    private static final int SURFACE = Color.parseColor("#171B22");
    private static final int ACCENT = Color.parseColor("#4C8DFF");
    private static final int TEXT = Color.parseColor("#E7EAF0");
    private static final int MUTED = Color.parseColor("#9AA4B2");
    private static final int DANGER = Color.parseColor("#E05D5D");

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean rootReady = false;

    private LinearLayout root;
    private TextView statusView;
    private TextView logView;
    private EditText pkgInput;
    private EditText moduleInput;
    private EditText cmdInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ShizukuBridge.init(this);
        buildUi();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ShizukuBridge.unbind();
        io.shutdownNow();
    }

    // ---------------------------------------------------------------- UI helpers

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView text(String value, float size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private LinearLayout card(String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(SURFACE);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor("#222833"));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        root.addView(card, lp);
        TextView header = text(title, 16, ACCENT);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setPadding(0, 0, 0, dp(8));
        card.addView(header);
        return card;
    }

    private Button button(String label, boolean danger, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Color.WHITE);
        b.setMinHeight(dp(42));
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setBackgroundTintList(ColorStateList.valueOf(danger ? DANGER : ACCENT));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void row(LinearLayout parent, View... views) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        for (View v : views) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            row.addView(v, lp);
        }
        parent.addView(row);
    }

    private EditText edit(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setTextSize(13);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        e.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        return e;
    }

    private void addEdit(LinearLayout parent, EditText input) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(4));
        parent.addView(input, lp);
    }

    private void appendLog(String line) {
        String current = logView.getText().toString();
        String next = line + "\n" + current;
        if (next.length() > 60000) next = next.substring(0, 60000) + "\n...[truncated]";
        logView.setText(next);
    }

    private void runTask(String label, java.util.concurrent.Callable<String> task) {
        appendLog("▶ " + label);
        io.execute(() -> {
            String result;
            try {
                result = task.call();
            } catch (Throwable t) {
                result = "[" + t.getClass().getSimpleName() + "] " + t.getMessage();
            }
            final String out = result == null ? "" : result;
            main.post(() -> appendLog(out));
        });
    }

    private String runAuto(String command) {
        if (rootReady) {
            return Shell.run(command, true);
        }
        if (ShizukuBridge.isReady()) {
            String out = ShizukuBridge.runShell(command);
            if (out != null) return out;
        }
        return Shell.run(command, false);
    }

    private void runCmd(String label, String command) {
        runTask(label, () -> runAuto(command));
    }

    private void runRoot(String label, String command) {
        runTask(label, () -> {
            if (!rootReady && !Shell.rootAvailable()) {
                return "[error] root (KernelSU su) not available";
            }
            rootReady = true;
            return Shell.run(command, true);
        });
    }

    private String safePackage() {
        String pkg = pkgInput.getText().toString().trim();
        if (!pkg.matches("[A-Za-z0-9_.]+")) {
            appendLog("[error] invalid package name: " + pkg);
            return null;
        }
        return pkg;
    }

    private String safeModule() {
        String module = moduleInput.getText().toString().trim();
        if (!module.matches("[A-Za-z0-9_.-]+")) {
            appendLog("[error] invalid module id: " + module);
            return null;
        }
        return module;
    }

    // ---------------------------------------------------------------- layout

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(14), dp(18), dp(14), dp(24));

        TextView title = text("Better iQOO", 26, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        TextView subtitle = text("KernelSU + Shizuku device control", 12, MUTED);
        subtitle.setPadding(0, 0, 0, dp(10));
        root.addView(subtitle);

        statusView = text("checking device…", 12, MUTED);
        statusView.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable statusBg = new GradientDrawable();
        statusBg.setColor(SURFACE);
        statusBg.setCornerRadius(dp(12));
        statusView.setBackground(statusBg);
        root.addView(statusView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout statusCard = card("设备状态");
        row(statusCard,
                button("刷新状态", false, this::refreshStatus),
                button("Shizuku 请求权限", false, () -> {
                    ShizukuBridge.requestPermission();
                    appendLog("Shizuku permission requested; check the Shizuku prompt.");
                }));
        row(statusCard,
                button("KernelSU / root 信息", false, this::showRootInfo),
                button("读取电池与旁路", false, this::showBatteryBypass));

        // Bypass charging (vivo V2445A / iQOO Z10x paths from docs/bypass_charging.md)
        LinearLayout bypass = card("旁路充电（vivo CMS / VFCS）");
        row(bypass,
                button("旁路 ON", false, () -> runRoot("旁路充电 ON",
                        "echo 1 > /sys/class/cms_class/game_bypass_charge_flag && cat /sys/class/cms_class/game_bypass_charge_flag")),
                button("旁路 OFF", false, () -> runRoot("旁路充电 OFF",
                        "echo 0 > /sys/class/cms_class/game_bypass_charge_flag && cat /sys/class/cms_class/game_bypass_charge_flag")));
        row(bypass,
                button("强制旁路 ON", true, () -> runRoot("强制旁路 ON",
                        "echo 1 > /sys/class/vfcs_class/debug_force_bypass && cat /sys/class/vfcs_class/debug_force_bypass")),
                button("强制旁路 OFF", false, () -> runRoot("强制旁路 OFF",
                        "echo 0 > /sys/class/vfcs_class/debug_force_bypass && cat /sys/class/vfcs_class/debug_force_bypass")));
        row(bypass,
                button("persist 开", false, () -> runRoot("vivo bypass persist ON",
                        "setprop persist.vivo.all_bypass_charge_support 1; setprop persist.vivo.game_bypass_charge_support 1; setprop persist.vivo.game_bypass_charge_flag 1; getprop persist.vivo.game_bypass_charge_flag")),
                button("persist 关", false, () -> runRoot("vivo bypass persist OFF",
                        "setprop persist.vivo.game_bypass_charge_flag 0; getprop persist.vivo.game_bypass_charge_flag")));
        row(bypass,
                button("Settings 开关 ON", false, () -> runRoot("secure director ON",
                        "settings put secure settings_battery_charge_director_game_cube 1; settings get secure settings_battery_charge_director_game_cube")),
                button("Settings 开关 OFF", false, () -> runRoot("secure director OFF",
                        "settings put secure settings_battery_charge_director_game_cube 0; settings get secure settings_battery_charge_director_game_cube")));
        row(bypass,
                button("keep_soc 80", false, () -> runRoot("keep_soc 80",
                        "echo 80 > /sys/class/cms_class/keep_soc; settings put secure smart_charge_upper_value 80; cat /sys/class/cms_class/keep_soc")),
                button("keep_soc 100", false, () -> runRoot("keep_soc 100",
                        "echo 100 > /sys/class/cms_class/keep_soc; settings put secure smart_charge_upper_value 100; cat /sys/class/cms_class/keep_soc")));
        row(bypass,
                button("停充 ON", true, () -> runRoot("disable_charge ON",
                        "echo 1 > /sys/class/cms_class/disable_charge; cat /sys/class/cms_class/disable_charge")),
                button("停充 OFF", false, () -> runRoot("disable_charge OFF",
                        "echo 0 > /sys/class/cms_class/disable_charge; cat /sys/class/cms_class/disable_charge")));
        row(bypass,
                button("读取 CMS 状态", false, () -> runRoot("CMS/VFCS status",
                        "echo game_bypass=$(cat /sys/class/cms_class/game_bypass_charge_flag 2>/dev/null); " +
                        "echo debug_force=$(cat /sys/class/vfcs_class/debug_force_bypass 2>/dev/null); " +
                        "echo disable_charge=$(cat /sys/class/cms_class/disable_charge 2>/dev/null); " +
                        "echo keep_soc=$(cat /sys/class/cms_class/keep_soc 2>/dev/null); " +
                        "echo keep_chg_soc=$(cat /sys/class/cms_class/keep_chg_soc 2>/dev/null)")),
                button("dmesg 旁路日志", false, () -> runRoot("dmesg bypass",
                        "dmesg | grep -E 'GAME_BYPASS|game_bypass|byps=' | tail -20")));

        // Power & performance
        LinearLayout power = card("电源 / 性能 / 系统");
        row(power,
                button("重启", true, () -> runRoot("reboot", "reboot")),
                button("重启 Recovery", true, () -> runRoot("reboot recovery", "reboot recovery")),
                button("Bootloader", true, () -> runRoot("reboot bootloader", "reboot bootloader")));
        row(power,
                button("关机", true, () -> runRoot("power off", "svc power shutdown")),
                button("锁屏", false, () -> runCmd("lock screen", "input keyevent 26")),
                button("亮屏", false, () -> runCmd("wake screen", "input keyevent 224")));
        row(power,
                button("CPU performance", false, () -> runRoot("CPU performance",
                        "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do echo performance > $f; done; cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor")),
                button("CPU schedutil", false, () -> runRoot("CPU schedutil",
                        "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do echo schedutil > $f; done; cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor")));
        row(power,
                button("动画关闭", false, () -> runCmd("animations off",
                        "settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0")),
                button("动画恢复", false, () -> runCmd("animations on",
                        "settings put global window_animation_scale 1; settings put global transition_animation_scale 1; settings put global animator_duration_scale 1")));
        row(power,
                button("刷新率 120", false, () -> runCmd("refresh 120", "settings put system peak_refresh_rate 120; settings put system min_refresh_rate 120")),
                button("刷新率自动", false, () -> runCmd("refresh auto", "settings delete system peak_refresh_rate; settings delete system min_refresh_rate")));
        row(power,
                button("杀后台", true, () -> runCmd("am kill-all", "am kill-all")),
                button("Doze idle", false, () -> runRoot("force idle", "dumpsys deviceidle force-idle")));
        row(power,
                button("读取 CPU/频率", false, () -> runCmd("cpu info",
                        "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do echo -n \"$f=\"; cat $f; done; cat /proc/loadavg")),
                button("读取系统设置", false, () -> runCmd("settings",
                        "echo window=$(settings get global window_animation_scale); echo peak=$(settings get system peak_refresh_rate); echo min=$(settings get system min_refresh_rate)")));

        // Apps
        LinearLayout apps = card("应用管理（pm / am）");
        pkgInput = edit("package name", "com.vivo.gamecube");
        addEdit(apps, pkgInput);
        row(apps,
                button("第三方包列表", false, () -> runCmd("packages -3", "pm list packages -3")),
                button("应用详情", false, () -> {
                    String pkg = safePackage();
                    if (pkg != null) runCmd("dumpsys package " + pkg, "dumpsys package " + pkg + " | head -120");
                }),
                button("启动应用", false, () -> {
                    String pkg = safePackage();
                    if (pkg != null) runCmd("launch " + pkg, "monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1");
                }));
        row(apps,
                button("强制停止", true, () -> {
                    String pkg = safePackage();
                    if (pkg != null) runCmd("force-stop " + pkg, "am force-stop " + pkg);
                }),
                button("清除数据", true, () -> {
                    String pkg = safePackage();
                    if (pkg != null) runCmd("clear " + pkg, "pm clear " + pkg);
                }),
                button("禁用", true, () -> {
                    String pkg = safePackage();
                    if (pkg != null) runCmd("disable " + pkg, "pm disable-user --user 0 " + pkg);
                }));
        row(apps,
                button("启用", false, () -> {
                    String pkg = safePackage();
                    if (pkg != null) runCmd("enable " + pkg, "pm enable " + pkg);
                }),
                button("卸载", true, () -> {
                    String pkg = safePackage();
                    if (pkg != null) runCmd("uninstall " + pkg, "pm uninstall --user 0 " + pkg);
                }),
                button("全部包", false, () -> runCmd("packages all", "pm list packages")));

        // Processes & network
        LinearLayout net = card("进程 / 网络 / 连接");
        row(net,
                button("进程列表", false, () -> runCmd("processes", "ps -A -o PID,USER,NAME,ARGS | head -150")),
                button("监听端口", false, () -> runCmd("ss -tulpn", "ss -tulpn")),
                button("IP / 路由", false, () -> runCmd("ip info", "ip -brief addr; echo; ip route")));
        row(net,
                button("Wi-Fi ON", false, () -> runCmd("wifi on", "svc wifi enable")),
                button("Wi-Fi OFF", false, () -> runCmd("wifi off", "svc wifi disable")),
                button("数据 ON", false, () -> runCmd("data on", "svc data enable")));
        row(net,
                button("数据 OFF", false, () -> runCmd("data off", "svc data disable")),
                button("私有DNS off", false, () -> runCmd("private dns off", "settings put global private_dns_mode off")),
                button("私有DNS auto", false, () -> runCmd("private dns auto", "settings put global private_dns_mode opportunistic")));
        row(net,
                button("网络状态", false, () -> runCmd("connectivity", "dumpsys connectivity | head -100")),
                button("Wi-Fi 信息", false, () -> runCmd("wifi info", "cmd wifi status; ip -brief addr show wlan0")));

        // KernelSU modules
        LinearLayout ksu = card("KernelSU / 模块");
        moduleInput = edit("module id", "QSC_Battery");
        addEdit(ksu, moduleInput);
        row(ksu,
                button("模块列表", false, () -> runRoot("KernelSU modules",
                        "for d in /data/adb/modules/*; do echo \"== $d\"; cat \"$d/module.prop\" 2>/dev/null; [ -f \"$d/disable\" ] && echo 'DISABLED'; done")),
                button("模块日志", false, () -> runRoot("QSC_Battery log", "tail -100 /data/adb/modules/QSC_Battery/data/log.log 2>/dev/null")));
        row(ksu,
                button("禁用模块", true, () -> {
                    String module = safeModule();
                    if (module != null) runRoot("disable module " + module, "touch /data/adb/modules/" + module + "/disable; ls -l /data/adb/modules/" + module);
                }),
                button("启用模块", false, () -> {
                    String module = safeModule();
                    if (module != null) runRoot("enable module " + module, "rm -f /data/adb/modules/" + module + "/disable; ls -l /data/adb/modules/" + module);
                }));

        // Terminal / logcat
        LinearLayout terminal = card("终端 / Logcat");
        cmdInput = edit("shell command", "id; getprop ro.product.model; getprop ro.build.version.release");
        addEdit(terminal, cmdInput);
        row(terminal,
                button("Root 执行", false, () -> runRoot("root shell", cmdInput.getText().toString())),
                button("Shizuku 执行", false, () -> runTask("shizuku shell", () -> {
                    String out = ShizukuBridge.runShell(cmdInput.getText().toString());
                    return out == null ? "[error] Shizuku not ready or no permission" : out;
                })),
                button("本地 sh", false, () -> runTask("local sh", () -> Shell.run(cmdInput.getText().toString(), false))));
        row(terminal,
                button("Logcat 300", false, () -> runCmd("logcat", "logcat -d -t 300")),
                button("清空输出", false, () -> logView.setText("")));

        // Output
        LinearLayout output = card("输出");
        logView = text("", 11, TEXT);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable logBg = new GradientDrawable();
        logBg.setColor(Color.parseColor("#0A0C10"));
        logBg.setCornerRadius(dp(8));
        logView.setBackground(logBg);
        output.addView(logView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(280)));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);
    }

    // ---------------------------------------------------------------- actions

    private void refreshStatus() {
        appendLog("▶ refresh status");
        io.execute(() -> {
            boolean root = Shell.rootAvailable();
            rootReady = root;
            String model = Shell.run("getprop ro.product.model", false).trim();
            String android = Shell.run("getprop ro.build.version.release", false).trim();
            String sdk = Shell.run("getprop ro.build.version.sdk", false).trim();
            String kernel = Shell.run("uname -r", false).trim();
            String bat = Shell.run(
                    "echo cap=$(cat /sys/class/power_supply/battery/capacity 2>/dev/null); " +
                    "echo status=$(cat /sys/class/power_supply/battery/status 2>/dev/null); " +
                    "echo cur=$(cat /sys/class/power_supply/battery/current_now 2>/dev/null); " +
                    "echo temp=$(cat /sys/class/power_supply/battery/temp 2>/dev/null)", false).trim();
            String bypass = root ? Shell.run(
                    "echo game_bypass=$(cat /sys/class/cms_class/game_bypass_charge_flag 2>/dev/null); " +
                    "echo debug_force=$(cat /sys/class/vfcs_class/debug_force_bypass 2>/dev/null); " +
                    "echo disable_charge=$(cat /sys/class/cms_class/disable_charge 2>/dev/null); " +
                    "echo keep_soc=$(cat /sys/class/cms_class/keep_soc 2>/dev/null)", true).trim() : "root unavailable";
            String shizuku = ShizukuBridge.status();
            String status = "Device: " + model + "  Android " + android + " (SDK " + sdk + ")\n" +
                    "Kernel: " + kernel + "\n" +
                    "Root/KernelSU: " + (root ? "available (uid=0)" : "unavailable") + "\n" +
                    "Shizuku: " + shizuku + "\n" +
                    "Battery: " + bat.replace('\n', ' ') + "\n" +
                    "Bypass: " + bypass.replace('\n', ' ');
            main.post(() -> {
                statusView.setText(status);
                appendLog(status);
            });
        });
    }

    private void showRootInfo() {
        runTask("KernelSU/root info", () -> {
            rootReady = Shell.rootAvailable();
            return Shell.run("id; su -v 2>/dev/null; getprop ro.product.model; getprop ro.build.version.release; uname -a; ls -ld /data/adb/modules /data/adb/ksud 2>/dev/null; cat /proc/version", true);
        });
    }

    private void showBatteryBypass() {
        runTask("battery/bypass", () -> {
            rootReady = Shell.rootAvailable();
            return Shell.run(
                    "dumpsys battery | head -40; echo '--- nodes ---'; " +
                    "for f in /sys/class/cms_class/game_bypass_charge_flag /sys/class/cms_class/disable_charge /sys/class/cms_class/keep_soc /sys/class/cms_class/keep_chg_soc /sys/class/vfcs_class/debug_force_bypass; do echo \"$f=$(cat $f 2>/dev/null)\"; done; " +
                    "echo '--- props ---'; getprop | grep -E 'vivo.*bypass|vivo.*charge|persist.vivo.battery' ; " +
                    "echo '--- secure ---'; settings get secure settings_battery_charge_director; settings get secure settings_battery_charge_director_game_cube; settings get secure smart_charge_upper_value",
                    true);
        });
    }
}
