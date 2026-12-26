package io.github.fkstubs.statusbarbattery

import android.view.View
import java.lang.reflect.Field
import java.util.WeakHashMap

/**
 * 从系统的 LocationBasedBatteryViewModel 上取数据。
 *
 * 这些字段是 ColorOS 内部实现，名字取自 ColorOS 17 的 dex：
 *   com.oplus.systemui.statusbar.pipeline.battery.ui.viewmodel.LocationBasedBatteryViewModel
 *     - public int batteryLevel        // 0..100
 *     - private MutableStateFlow batteryCharge
 *     - public int chargeIconColor
 *
 * 所有反射都做了兜底：拿不到就返回默认值，绝不让状态栏崩掉。
 */
internal object BatteryDataSource {

    private val vmByView = WeakHashMap<View, Any>()

    private var batteryLevelField: Field? = null
    private var batteryChargeField: Field? = null
    private var chargeIconColorField: Field? = null
    private var fieldsResolved = false

    fun remember(view: View, viewModel: Any) {
        vmByView[view] = viewModel
    }

    fun viewModelOf(view: View): Any? = vmByView[view]

    private fun resolve(vm: Any) {
        if (fieldsResolved) return
        val cls = vm.javaClass
        batteryLevelField = runCatching { cls.getDeclaredField("batteryLevel") }
            .getOrNull()?.apply { isAccessible = true }
        batteryChargeField = runCatching { cls.getDeclaredField("batteryCharge") }
            .getOrNull()?.apply { isAccessible = true }
        chargeIconColorField = runCatching { cls.getDeclaredField("chargeIconColor") }
            .getOrNull()?.apply { isAccessible = true }
        fieldsResolved = true
    }

    /**
     * 系统算好的充电图标颜色（快充蓝/VOOC 绿/普通白），
     * 直接透传，没在充时可能返回 0。
     */
    fun chargeIconColor(view: View): Int {
        val vm = vmByView[view] ?: return 0
        resolve(vm)
        return runCatching {
            val f = chargeIconColorField ?: return 0
            f.getInt(vm)
        }.getOrDefault(0)
    }

    fun batteryLevel(view: View): Int {
        val vm = vmByView[view] ?: return 0
        resolve(vm)
        return runCatching {
            val f = batteryLevelField ?: return 0
            f.getInt(vm)
        }.getOrDefault(0)
    }

    /**
     * 是否充电中。
     *
     * 优先用 BatteryManager 的 plugged/status（不依赖 ColorOS 内部字段）：
     *  - plugged != 0  或  status == CHARGING/FULL  → 充电中
     * 拿不到再回退到 batteryCharge 的 flow 值。
     */
    fun isCharging(view: View): Boolean {
        val bm = runCatching {
            view.context.getSystemService(android.content.Context.BATTERY_SERVICE)
                as? android.os.BatteryManager
        }.getOrNull()

        if (bm != null) {
            // getIntProperty 在 API 21+ 可用；BATTERY_PROPERTY_STATUS 的取值等同 dumpsys 的 status
            val status = runCatching {
                bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_STATUS)
            }.getOrNull()
            if (status != null && status != INVALID_PROPERTY) {
                // BatteryManager.BATTERY_STATUS_CHARGING = 2, FULL = 5,
                // DISCHARGING = 3, NOT_CHARGING = 4, UNKNOWN = 1
                return status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == android.os.BatteryManager.BATTERY_STATUS_FULL
            }
        }

        // 回退：读 ViewModel 里的 batteryCharge
        val vm = vmByView[view] ?: return false
        resolve(vm)
        return runCatching {
            val f = batteryChargeField ?: return false
            val flow = f.get(vm) ?: return false
            val value = flow.javaClass.getMethod("getValue").invoke(flow) ?: return false
            val name = (value as? Enum<*>)?.name ?: value.toString()
            name.contains("CHARG", ignoreCase = true) && !name.contains("DISCHARG", ignoreCase = true)
        }.getOrDefault(false)
    }

    private const val INVALID_PROPERTY = Int.MIN_VALUE
}
