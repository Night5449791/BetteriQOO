# Better iQOO

Local Android device management app for vivo V2445A / iQOO Z10x (OriginOS 15 / Android 15),
using **KernelSU root** (`su`) first and **Shizuku** shell fallback. UI is built with
[Compose Miuix UI](https://github.com/compose-miuix-ui/miuix).

Reference device data: [`docs/adbresult.md`](docs/adbresult.md),
[`docs/bypass_charging.md`](docs/bypass_charging.md).

## UI

The app uses a KernelSU-Miuix-style **bottom tab layout** with five tabs:

| Tab | Content |
|---|---|
| 设备 | Device status card, KernelSU/Shizuku permissions, battery metrics, KernelSU modules, diagnostics |
| 旁路 | Bypass status card, switches for bypass / force bypass / stop charging, charge-limit slider, persistence switches |
| 系统 | Performance & display, network switches, private DNS dropdown, processes/ports, power menu |
| 应用 | Package input, launch / details / stop / clear / disable / uninstall, package lists |
| 终端 | Shell command field, execution mode tabs (自动 / Root / Shizuku / 本地), logcat, full output |

Actions are exposed as Miuix `Card` + `SwitchPreference` / `SliderPreference` / `ArrowPreference`
rows instead of button grids. Destructive actions (force-stop, clear data, disable, uninstall,
module disable, reboot, shutdown) ask for confirmation in a `WindowDialog`. The top bar shows a
per-tab refresh action and a progress indicator while a task is running; each tab shows its
latest output at the bottom.

## Features

- Device status dashboard: model, Android, kernel, KernelSU/root, Shizuku, battery, bypass nodes.
- Bypass charging controls (vivo CMS/VFCS):
  - `/sys/class/cms_class/game_bypass_charge_flag`
  - `/sys/class/vfcs_class/debug_force_bypass`
  - `persist.vivo.*bypass*` properties (switch reflects `game_bypass_charge_flag`,
    `game_bypass_charge_support` and `all_bypass_charge_support`)
  - `secure settings_battery_charge_director_game_cube` (switch)
  - `keep_soc` slider (80–100%) backed by `keep_soc` and `smart_charge_upper_value`,
    plus `disable_charge`, `keep_chg_soc` readout
  - dmesg bypass log
- Power/performance: reboot/recovery/bootloader/shutdown, screen lock/wake, CPU governor,
  animation scales, refresh rate, kill background, force idle.
- App manager: list packages, package details, launch, force-stop, clear data, disable/enable,
  uninstall.
- Process/network: process list, listening sockets, IP/routes, Wi-Fi/data toggles, private DNS.
- KernelSU modules: list module.prop, enable/disable module, QSC_Battery log.
- Terminal: root (`su -c`), Shizuku UserService (`uid 2000`), local `sh`, logcat.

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
- Open the **设备** tab and tap the **Shizuku** row after Shizuku is running; grant the in-app
  permission prompt. The row state then refreshes to `已就绪`.
- Root commands work without Shizuku when KernelSU `su` is available.

## Notes

- Device-specific sysfs paths come from the captured device snapshot; other devices may differ.
- Some commands require root; the UI shows errors when root is unavailable.
- `docs/` contains the redacted ADB snapshot used to derive these controls.
