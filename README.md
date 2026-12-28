# 信号电池融合 
**纯AI无手搓内容**

把 ColorOS 状态栏的电池图标替换成「胶囊卡片」的 LSPosed 模块
- 胶囊里可显示网络制式 / 电量数字 / 双卡信号 / 实时网速，支持在 App 里调大小和位置。

> ⚠️ 这个包只测试了**ColorOS 17**两个版本。

---

## 系统要求

| 项 | 要求 |
|---|---|
| 系统 | **ColorOS 17**（Android 17）—— 模块 hook 的是 ColorOS 的 `StatBatteryMeterView`，其它厂商 ROM 不适用 |
| 框架 | **LSPosed**（需 Zygisk / KernelSU / Magisk 之一）|
| Xposed API | **libxposed 102+**（LSPosed v2.1.0 已支持）|
| Android | **14 及以上**（minSdk 34，targetSdk 37）|

> 说明：本模块只会 hook 系统界面（`com.android.systemui`），在作用域里勾选即可。
