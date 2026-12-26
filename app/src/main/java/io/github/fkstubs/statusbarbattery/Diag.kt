package io.github.fkstubs.statusbarbattery

/**
 * 诊断日志出口。
 *
 * libxposed 的 log() 是 XposedModule 的实例方法，BatteryRenderer 拿不到，
 * 所以模块初始化时把 logger 挂到这里，渲染层通过它输出到 LSPosed 的 modules 日志。
 */
internal object Diag {
    @Volatile
    var logger: ((String) -> Unit)? = null
}
