# Bypass Charging Investigation Notes（vivo V2445A / iQOO Z10x）

配套原始键值文件：[`adbresult.md`](./adbresult.md)

## 1. 这份数据是什么

`adbresult.md` 是通过 ADB（TCP 连接，KernelSU `su` 提权到 root）从 vivo V2445A（iQOO Z10x，OriginOS 15 / Android 15，MTK 平台）抓取的完整 key-value 快照，用于分析**旁路充电（Bypass Charging / 游戏旁路供电）**的系统机制。共 12 节：

| 节 | 内容 | 用途 |
|---|---|---|
| 1 | 设备与 root 信息 | 确认机型、系统版本、内核版本、KernelSU `su` 可用性 |
| 2 | `getprop` 全量属性 | 完整 Android property 表（隐私值已脱敏） |
| 3 | `dumpsys battery` | BatteryService 状态：AC 供电、电量、电压、充电状态 |
| 4 | 旁路充电关键键值 | sysfs 节点、vivo 属性、Settings 开关 |
| 5 | `/sys/class/cms_class` 全节点 | vivo CMS（Charge Management Service）充电管理内核类 |
| 6 | `/sys/class/vfcs_class` 全节点 | vivo VFCS 快充协议/充电状态机内核类 |
| 7 | `/sys/class/power_supply` 关键读数 | 标准电源节点（battery / ac / usb / primary_chg / vfcs-*） |
| 8 | SELinux labels | 节点权限、属主与 context |
| 9 | kallsyms + dmesg 证据 | 内核函数符号与旁路投票日志 |
| 10 | GameCube 应用信息 | vivo 游戏魔盒进程、包信息、dex 中出现的相关键名 |
| 11 | KernelSU 模块与 `/data/adb` | 模块列表与 QSC_Battery 模块日志 |
| 12 | 进程与服务 | 充电/游戏相关进程、binder 服务 |

## 2. 旁路充电工作机制

1. **用户/应用层**：`com.vivo.gamecube`（vivo 游戏魔盒，system 应用，shared uid 1000，SELinux `system_app`）负责开关与持久化。
   - 相关属性：`persist.vivo.game_bypass_charge_support`（能力）、`persist.vivo.all_bypass_charge_support`（全局能力）、`persist.vivo.game_bypass_charge_flag`（状态）。
   - 相关 Settings：`secure settings_battery_charge_director`、`secure settings_battery_charge_director_game_cube`。
   - 这些键名只出现在 `GameCube.apk` 的 dex 中，系统框架 jar 里没有。

2. **内核接口**：`/sys/class/cms_class/game_bypass_charge_flag`（`system:system 0664`，SELinux context `u:object_r:debugfs_fuelsummary:s0`），由内核模块 **`vfcs_cms_core`** 注册。
   - show：`game_bypass_charge_flag_show`
   - store：`game_bypass_charge_flag_store` → `vfcs_cms_scene_chg_game_bypass_charge_cb`

3. **生效方式（投票限流，不是硬件切断电池）**：写 `1` 后回调通过 VOTER 框架给 `USER_IBAT` 投 `GAME_BYPASS_CHARGE_EVENT,32` 票，电流值来自 `vfcs_get_bypass_switch_current`：
   - 普通充电：约 300 mA
   - 快充协议（VFC 等）：约 1800 mA
   - 写 `0` 撤销投票，恢复正常充电。
   - 效果：适配器电流优先供系统负载，电池仅极小电流充电/几乎不充，降低游戏边充边玩发热。

4. **调试强制旁路**：`/sys/class/vfcs_class/debug_force_bypass`（root 0664）由 `vfcs_core` 提供。
   - 写 `1` 后 dmesg `vfcs_loop_charge_protocol` 出现 `debug(byps=1,...)`，并置 `force_switch_usbsel=1`。
   - 写 `0` 恢复 `byps=0`。
   - 该节点是 root 调试入口，重启后复位。

## 3. 手动命令（已实测）

```bash
# 通过 sysfs 启用/关闭旁路充电（需要 root）
adb shell su -c 'echo 1 > /sys/class/cms_class/game_bypass_charge_flag'
adb shell su -c 'echo 0 > /sys/class/cms_class/game_bypass_charge_flag'

# 调试强制旁路
adb shell su -c 'echo 1 > /sys/class/vfcs_class/debug_force_bypass'
adb shell su -c 'echo 0 > /sys/class/vfcs_class/debug_force_bypass'

# 验证
adb shell su -c 'dmesg | grep -E "GAME_BYPASS|game_bypass|byps=" | tail -10'
```

实测 dmesg 证据：

```text
vfcs-cms: vfcs_cms_scene_chg_game_bypass_charge_cb: game_bypass_charge_flag=1,ui_soc=80,wls_rx_online=0
vfcs-cms: vfcs_cms_scene_chg_game_bypass_charge_cb: game_bypass_charge chg vote
VOTER: vote: USER_IBAT: GAME_BYPASS_CHARGE_EVENT,32 voting on of val=300
vfcs: vfcs_loop_charge_protocol: [MAIN_SM:CHG] ... debug(byps=1,m_sm=0,fcc=0 fdis=0,prot=0x0)
```

## 4. 抓取时的状态（快照时刻）

- `game_bypass_charge_flag = 1`（快照时处于开启）
- `debug_force_bypass = 0`
- `persist.vivo.all_bypass_charge_support = 1`（之前手动设置并保留）
- `persist.vivo.game_bypass_charge_support = 1`
- `persist.vivo.game_bypass_charge_flag = 1`
- `secure/settings_battery_charge_director_game_cube = 0`（快照时已为 0，与 sysfs 不同步）
- `keep_soc = vote:80,6:80,`（QSC_Battery 模块的 80% 停充策略）

## 5. 脱敏说明（`[REDACT]`）

以下 key 的值在 `adbresult.md` 中被替换为 `[REDACT]`，原因如下：

| Key | 原始含义 | 脱敏原因 |
|---|---|---|
| `ro.boot.serialno` / `ro.serialno` / `ro.vendor.vivo.serialno` | 设备序列号（SN） | 唯一硬件标识，可用于保修/身份关联 |
| `persist.adb.wifi.guid` | ADB over Wi-Fi 的 GUID（内含设备序列号） | 内含 SN 与 ADB 连接标识 |
| `gsm.sim.preiccid_0` / `gsm.sim.preiccid_1` | SIM 卡 ICCID 前缀 | 运营商 SIM 标识 |
| `persist.vendor.radio.imsconfig.hashed_last_iccid1/2`、`persist.vendor.radio.ls1icid`、`persist.vendor.radio.ls2icid` | 最近插入 SIM 的 ICCID 哈希 | 可关联 SIM 卡/运营商账户 |
| `vendor.ril.uim.subscriberid.1` / `.2` | IMSI（SIM 用户标识） | 运营商用户唯一标识 |
| `persist.netd.stable_secret` | IPv6 隐私地址稳定的 secret | 网络层跟踪/关联标识 |
| `net.hostname` | 设备主机名（含机型名） | 设备可识别名称 |
| `persist.bluetooth.name` | 蓝牙广播名（含机型名） | 设备可识别名称 |
| ADB 连接地址（文首） | 局域网 IP + 端口 | 内网地址，按隐私处理 |

说明：
- 抓取时 `getprop` 中未出现实际 MAC 地址、IMEI 明文、Wi-Fi SSID/BSSID、账户凭据等；如后续复核发现遗漏，按同样规则替换并在本表补充。
- 其余 `getprop` 键为系统功能/性能/日志级别/编译配置等公共或非个人属性，原样保留。
- 快照中的内核符号地址为 0（`kptr_restrict` 限制），不涉及地址泄露。
- 敏感词扫描覆盖整个快照（包括 dmesg、进程、SELinux 列表等），除上述条目外未发现设备序列号、IMSI、ICCID 哈希、局域网 IP 的残留。
