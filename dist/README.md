# 信号电池融合 (fkstubs-statusbarbattery)

把 ColorOS 状态栏的电池图标替换成「胶囊卡片」的 LSPosed 模块：胶囊里显示网络制式 / 电量数字 / 双卡信号 / 实时网速，支持在 App 里调大小和位置。

## 安装包

- `fkstubs-statusbarbattery-debug.apk`（debug 版，约 2.6MB）

### 系统要求

| 项 | 要求 |
|---|---|
| Android | **14 及以上**（minSdk 34，targetSdk 37）|
| 系统 | **ColorOS 17**（Android 17 版）——模块 hook 的是 ColorOS 的 `StatBatteryMeterView`，其它厂商的 ROM 不适用 |
| 框架 | **LSPosed**（需 Zygisk/KernelSU/Magisk 之一）|
| Xposed API | **libxposed 102+**（LSPosed v2.1.0 已支持）|

> ⚠️ 这个包只能用在 **ColorOS 17** 上。AOSP / HyperOS / 三星 OneUI 等系统状态栏的电池实现不同，模块找不到 hook 点（`StatBatteryMeterView not found`），不会生效也不会崩。

---

## 安装流程

### 1. 装 APK

```bash
adb install -f fkstubs-statusbarbattery-debug.apk
```

或把 APK 拷到手机，用文件管理器点击安装（需允许「安装未知来源应用」）。

### 2. 在 LSPosed 里启用模块

打开 **LSPosed 管理器** → **模块** → 找到「**信号电池融合**」：

1. 打开模块开关（启用）
2. 点进模块 → **作用域** → 勾选 **Android 系统界面（com.android.systemui）**
   - 如果列表里找不到「系统界面」，点右上角的「隐藏/显示系统应用」按钮打开显示
3. 保存

### 3. 重启 SystemUI（或重启手机）

```bash
adb shell su -c "pkill -f com.android.systemui"
```

等几秒 SystemUI 会自动重启。也可以直接重启手机。

### 4. 验证是否生效

看状态栏右上角：原来的电池图标应该变成了一个**胶囊**（里面有电量数字、信号格、网速）。

---

## 使用 / 调整

打开桌面上的「**信号电池融合**」App 就能调：

### 尺寸设置

| 项 | 默认 | 范围 |
|---|---|---|
| 网络制式字号 | 5.2 | 3 ~ 8 dp |
| 网速字号 | 5.4 | 3 ~ 8 dp |
| 信号格高度 | 6.5 | 3 ~ 10 dp |
| 电量数字字号 | 10.5 | 3 ~ 16 dp |
| 胶囊高度 | 20 | 12 ~ 26 dp |
| 胶囊宽度 | 0（自适应）| 0 ~ 60 dp |

### 位置偏移

| 项 | 范围 | 说明 |
|---|---|---|
| 制式左右偏移 | -12 ~ 12 dp | 正=右 |
| 制式上下偏移 | -12 ~ 12 dp | 正=下 |
| 胶囊整体左右移动 | -12 ~ 20 dp | 正=右 |

拖滑块 → 状态栏立即变（**不用重启 SystemUI**）。底部「恢复默认」一键还原。

页面顶部的「实时预览」胶囊会用示例数据显示当前尺寸。

---

## 常见问题

### 状态栏没有任何变化

1. **确认 LSPosed 里模块已启用、作用域勾了 `com.android.systemui`**
   → LSPosed 管理器 → 模块 → 点进「信号电池融合」→ 检查「已启用」和作用域
2. **重启 SystemUI**：`adb shell su -c "pkill -f com.android.systemui"`
3. **LSPosed 管理器没能正常安装**（常见）——LSPosed v2.1.0 的 manager 有时不会被装成 App。
   如果管理器里看不到任何模块，执行：
   ```bash
   adb shell su -c "pm install -r /data/adb/modules/zygisk_lsposed/manager.apk"
   ```
4. **看日志确认 hook 是否成功**（需要 root）：
   ```bash
   adb shell su -c "cat /data/adb/lspd/log/modules_*.log" | tail -20
   ```
   成功的话会看到：
   ```
   package loaded: com.android.systemui
   hooking bindViewModel(...)
   hooking onAttachedToWindow declared by StatBatteryMeterView
   hooking onDarkChanged
   ```
   如果只有 `StatBatteryMeterView not found, abort` → 这个 ROM 的类名不一样，模块不适用。

### 改完尺寸，锁屏和桌面大小不一致

这是旧版本的 bug（配置读不到会回退默认值）。当前版本已修，配置走 ContentProvider + 文件双通道。
如果复现，重启 SystemUI 一次即可。

### 调尺寸后没立即生效

- 正常应当 1 秒内自动刷新（模块用 ContentObserver + 文件 mtime 轮询双保险）
- 如果没动：退出 App 再重进一次试试
- 还不行 → 重启 SystemUI

### 状态栏原生的网速 / Wi-Fi / 无SIM卡提示还在

模块**本来就会隐藏**它们（`network_speed` / `wifi_combo` / `mobile_group` / `mobile_signal` / `carrier_text`）。
如果没隐藏，说明隐藏逻辑没跑起来（看上方日志里有没有 `hideNativeStatusIcons`）。

### 电量数字/信号颜色不对

- 未充电：跟随状态栏文字色（暗底白字 / 浅底黑字），与系统原电池一致
- 充电中：胶囊描边 + 电量数字变系统充电色（快充蓝 `#0080FF` / VOOC 绿 `#00BD13` / 普通白）
- 信号格始终不跟随充电变色

### 网络制式显示成 `--`

设备没连 Wi-Fi 也没插卡时会显示 `--`，正常。

---

## 工作原理（给想改代码的人）

模块 hook 的是 ColorOS 17 状态栏的电池视图：

```
com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView
```

hook 三个方法：
- `bindViewModel(LocationBasedBatteryViewModel)` — 拿电量 / 充电状态
- `onAttachedToWindow` — 视图进窗口树时替换
- `onDarkChanged` — 亮暗色切换

然后把这个 `StatBatteryMeterView` 设成 `GONE`，往它的父容器里插一个自定义的 `BracketBatteryView`（就是那个胶囊）。

### 源码结构

```
app/src/main/java/io/github/fkstubs/statusbarbattery/
├── BatteryFusionModule.kt    # libxposed 入口，hook 点
├── BatteryRenderer.kt        # 把自定义视图挂进状态栏 + 驱动数据
├── BracketBatteryView.kt     # 胶囊的绘制
├── BatteryDataSource.kt      # 反射读电量/充电色
├── NetworkState.kt           # 网络制式
├── SimState.kt               # 双卡信号
├── NetworkSpeed.kt           # 实时网速
├── SystemDrawables.kt        # 取系统 Wi-Fi 图标
├── BatteryStyleConfig.kt     # 尺寸配置 + 上下限
├── StyleConfigProvider.kt    # 配置 ContentProvider（跨进程）
├── StyleFileStore.kt         # 配置文件兜底
└── SettingsActivity.kt       # 设置界面
```

### 要适配别的 ColorOS 版本

改 [BatteryFusionModule.kt](app/src/main/java/io/github/fkstubs/statusbarbattery/BatteryFusionModule.kt) 里这两个常量：

```kotlin
const val TARGET_PACKAGE = "com.android.systemui"
const val STAT_BATTERY_VIEW = "com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView"
```

换 ROM 版本时类名可能变，需要重新从 SystemUI.apk 的 dex 里找。

---

## 卸载

1. LSPosed 管理器里禁用「信号电池融合」模块（或直接卸载）
2. 卸载 App：
   ```bash
   adb uninstall io.github.fkstubs.statusbarbattery
   ```
3. 重启 SystemUI：
   ```bash
   adb shell su -c "pkill -f com.android.systemui"
   ```
