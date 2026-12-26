# 信号电池融合 

把 ColorOS 状态栏的电池图标替换成「胶囊卡片」的 LSPosed 模块：胶囊里显示网络制式 / 电量数字 / 双卡信号 / 实时网速，支持在 App 里调大小和位置。

> ⚠️ 这个包只能用在 **ColorOS 17** 上。

---

## 系统要求

| 项 | 要求 |
|---|---|
| 系统 | **ColorOS 17**（Android 17）—— 模块 hook 的是 ColorOS 的 `StatBatteryMeterView`，其它厂商 ROM 不适用 |
| 框架 | **LSPosed**（需 Zygisk / KernelSU / Magisk 之一）|
| Xposed API | **libxposed 102+**（LSPosed v2.1.0 已支持）|
| Android | **14 及以上**（minSdk 34，targetSdk 37）|

> 说明：本模块只会 hook 系统界面（`com.android.systemui`），在作用域里勾选即可。

---

## 使用 / 调整

打开桌面上的「**信号电池融合**」App 就能调：




拖滑块 → 状态栏立即变（**不用重启 SystemUI**）。底部「恢复默认」一键还原。

页面顶部的「实时预览」胶囊会用示例数据显示当前尺寸。

