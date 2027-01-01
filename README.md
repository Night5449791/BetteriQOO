# Better iQOO

Local Android device management app for vivo V2445A / iQOO Z10x (OriginOS 15 / Android 15),
using **KernelSU root** (`su`) first and **Shizuku** shell fallback. UI is built with
[Compose Miuix UI](https://github.com/compose-miuix-ui/miuix), and the core shell / parsing
logic lives in a **Rust** native library (`rust/`, loaded over JNI via `RustCore`).

Reference device data: [`docs/adbresult.md`](docs/adbresult.md),
[`docs/bypass_charging.md`](docs/bypass_charging.md).

## UI

The app follows KernelSU's Miuix look (large collapsing top bar, 12dp page gutters, rounded
`Card` groups with `SwitchPreference` / `SliderPreference` / `ArrowPreference` rows, bottom
`NavigationBar`) and is split into six tabs:

| Tab | Content |
|---|---|
| Home | Minimal status card only (device, Android, battery, KernelSU / Shizuku); no controls |
| Prop | Every `getprop` property with a built-in Chinese description; `1`/`0` values use switches, other values use an inline text field + 应用 button; search, refresh and error feedback |
| System | Bypass charging controls (bypass / force bypass / stop charging, charge limit slider, persistence / director), performance & display, performance tweaks (硬件合成加速 / 解除高温降亮度 / 满血显卡), network switches, private DNS dropdown, processes/ports |
| 呼吸灯 | AW2027 RGB breathing light for iQOO Z10x / V2445A only (root required): 关闭 / 常亮 / 呼吸灯 / 七彩梦境; the dream mode cycles seven RGB colors instantly about every 350 ms while the hardware breathing envelope runs, current level 0–15, IMAX 5/10/15/30 mA, custom rise/hold/fall/off timings and cycle count for single-color breathing, register read/write; disabled on other models |
| Tweaking | CPU tuning (root required): **Qboost 调频** (Min/Max percentages 0–100 of cpuinfo_max_freq, maintained every 1.5s, reset on stop) and **MTK 调频** (per-cluster exact min/max frequency from cpufreq frequency table, optional MTK PPM sync, maintained every 1.5s, reset/ppm release on stop); shows probed clusters and recent output |
| 设置 | KernelSU / Shizuku permission status, default exec mode, **主题** sub-page (Light / Dark previews, follow system, Monet dynamic color with key color / palette style / color spec, pure black), and entries to the 应用管理 / 终端 sub-pages |

The **主题** sub-page mirrors KernelSU's Miuix theme page using Miuix's `ThemeController` and
blur / glass modules (Miuix 0.9.5-rc08):
- Light / dark preview cards, a follow-system switch, a Monet (dynamic color) toggle that reveals
  key color, `ThemePaletteStyle` (TonalSpot, Neutral, Vibrant, Expressive, Rainbow, FruitSalad,
  Monochrome, Fidelity, Content, Cmf) and `ThemeColorSpec` (Spec 2021 / Spec 2025) dropdowns, and a
  pure black AMOLED switch. Without a custom key color the seed comes from the system
  `system_accent1_600` Material You color, so the palette follows the wallpaper.
- **界面**: `模糊` (glass top bar + glass bottom bar with a live `LayerBackdrop` blur when runtime
  shaders are supported) and `界面缩放` (global density scale 80%–110%).
- **导航**: `悬浮底栏` (default Miuix bars or an iOS-style floating pill), `导航栏角标` (badge on
  Home with the number of active bypass / charging switches), `预测性返回手势` (toggles
  `ApplicationInfo.setEnableOnBackInvokedCallback` like KernelSU and recreates the activity),
  `横移返回手势` (predictive back swipe-dismiss animation for sub-pages) and `页面切换手势`
  (`原生` / `跨轴拦截`, wired to Miuix's `pagerGestureOverride` + `HorizontalPager`).

Destructive actions (force-stop, clear data, disable, uninstall, reboot, shutdown) ask for
confirmation in a `WindowDialog`. The top bar shows a per-tab refresh action
and a progress indicator while a task is running; sub-pages show a back button and hide the
bottom bar.

Prop writes run `setprop` through the default exec mode selected in 设置 (自动 / Root / Shizuku /
本地), then read the property back to verify; read-only `ro.*` properties and SELinux denials are
reported in a snackbar.

## Features

- Device status dashboard: model, Android, kernel, KernelSU/root, Shizuku, battery, bypass nodes.
- System property editor: full `getprop` list with built-in descriptions (exact names, prefix
  rules and namespace fallbacks), search by key/value/description, switch editing for `1`/`0`,
  text editing for other values, `setprop` + read-back verification.
- Bypass charging controls (vivo CMS/VFCS):
  - `/sys/class/cms_class/game_bypass_charge_flag`
  - `/sys/class/vfcs_class/debug_force_bypass`
  - `persist.vivo.*bypass*` properties (switch reflects `game_bypass_charge_flag`,
    `game_bypass_charge_support` and `all_bypass_charge_support`)
  - `secure settings_battery_charge_director_game_cube` (switch)
  - `keep_soc` slider (80–100%) backed by `keep_soc` and `smart_charge_upper_value`,
    plus `disable_charge`, `keep_chg_soc` readout
  - dmesg bypass log
- Performance: CPU governor, animation scales, refresh rate, kill background, force idle.
- Breathing light (iQOO Z10x / V2445A only, root required): 关闭 / 常亮 / 呼吸灯 / 七彩梦境 via
  `/sys/class/leds/led_breathe_vivo` (AW2027 RGB driver). 七彩梦境 uses a stoppable root loop to
  snap through seven RGB hues about every 350 ms while the hardware breathing envelope remains
  active. Single-color modes support preset colors + HSV picker, current level 0–15, IMAX
  (5/10/15/30 mA), custom breathing timings (rise/hold/fall/off 0–8300 ms) and cycle count for
  single-color breathing, plus raw register read/write (`reg`, `iic_int_rst`); disabled on other models.
- Performance tweaks (under System → 性能调校): 硬件合成加速 (`debug.sf.hw`),
  解除高温降亮度 (`pem_htp_level`, `brightness_for_pem`, `lock_screen_bright_on`), 满血显卡
  (vivo graphics `system` keys). Each command validates that its key exists on the device first
  (`settings get` / `getprop` list) and silently skips missing keys.
- CPU tuning (Tweaking tab, root required): Qboost percentage window (Min/Max 0–100%) and MTK
  per-cluster exact frequency selection (MHz). Background loop maintains scaling_min/max_freq
  every 1.5s; stop restores hardware defaults (and releases MTK PPM when present).
- App manager: list packages, package details, launch, force-stop, clear data, disable/enable,
  uninstall.
- Process/network: process list, listening sockets, IP/routes, Wi-Fi/data toggles, private DNS.
- Standalone app: no KernelSU module is required. Root (`su`) and Shizuku are only optional
  shell backends; every feature runs from the app itself.
- Terminal: root (`su -c`), Shizuku UserService (`uid 2000`), local `sh`, logcat.

## Rust core

`rust/` is a `cdylib` crate (`libbetteriqoo_core.so`) exposing JNI methods on
`com.betteriqoo.manager.RustCore`:

- `nativeRunShell` — runs `su -c` / `sh -c` with a timeout, merged output and `[exit N]` suffix
- `nativeRootAvailable` — `su -c id` check
- `nativeParseBypass` — parses `readBypassCommand()` output
- `nativeParseKeepSoc` — extracts the 80–100 charge limit
- `nativeParseProps` — parses `getprop` output into key/value pairs

Kotlin falls back to the previous Kotlin implementations if the library is missing or a JNI call
fails. CI builds the library with `cargo-ndk` for `arm64-v8a`, `armeabi-v7a` and `x86_64` into
`app/src/main/jniLibs` before Gradle packages the APK.

## Build

Local:

```bash
./gradlew :app:assembleDebug
```

CI: `.github/workflows/build.yml` builds the debug APK on push / workflow_dispatch and uploads
artifact `betteriqoo-debug-apk`.

## Shizuku

- Provider: `rikka.shizuku.ShizukuProvider` (`${applicationId}.shizuku`).
- UserService: `ShizukuShellService` exposes `IShellService.runShell()` over Shizuku.
- Open the **设置** tab and tap the **Shizuku** row after Shizuku is running; grant the in-app
  permission prompt. The row state then refreshes to `已就绪`.
- Root commands work without Shizuku when KernelSU `su` is available.

## Notes

- Device-specific sysfs paths come from the captured device snapshot; other devices may differ.
- Some commands require root; the UI shows errors when root is unavailable.
- `docs/` contains the redacted ADB snapshot used to derive these controls.
