# Better iQOO

Local Android device management app for vivo V2445A / iQOO Z10x (OriginOS 15 / Android 15),
using **KernelSU root** (`su`) first and **Shizuku** shell fallback. UI is built with
[Compose Miuix UI](https://github.com/compose-miuix-ui/miuix).

Reference device data: [`docs/adbresult.md`](docs/adbresult.md),
[`docs/bypass_charging.md`](docs/bypass_charging.md).

## Features

- Device status dashboard: model, Android, kernel, KernelSU/root, Shizuku, battery, bypass nodes.
- Bypass charging controls (vivo CMS/VFCS):
  - `/sys/class/cms_class/game_bypass_charge_flag`
  - `/sys/class/vfcs_class/debug_force_bypass`
  - `persist.vivo.*bypass*` properties
  - `secure settings_battery_charge_director_game_cube`
  - `keep_soc`, `disable_charge`, `keep_chg_soc`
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
- Tap **Shizuku 请求权限** in the app after Shizuku is running; grant the permission prompt.
- Root commands work without Shizuku when KernelSU `su` is available.

## Notes

- Device-specific sysfs paths come from the captured device snapshot; other devices may differ.
- Some commands require root; the UI shows errors when root is unavailable.
- `docs/` contains the redacted ADB snapshot used to derive these controls.
