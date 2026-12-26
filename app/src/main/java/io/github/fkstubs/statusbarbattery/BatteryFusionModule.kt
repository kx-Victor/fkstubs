package io.github.fkstubs.statusbarbattery

import android.view.View
import android.view.ViewGroup
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

private const val TAG = "BatteryFusion"

/**
 * LSPosed 妯″潡鍏ュ彛銆?
 *
 * 鍙綔鐢ㄤ簬 com.android.systemui锛圕olorOS 17 鐘舵€佹爮鐢垫睜瀹炵幇锛夛細
 *   com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView
 *
 * 瀹冩槸 BaseBatteryMeterView -> LinearLayout 鐨勫瓙绫伙紝`bindViewModel` 鎶?
 * LocationBasedBatteryViewModel 缁戣繘鏉ワ紝涔嬪悗鐢?BatteryViewBinder 椹卞姩鏁村潡瑙嗗浘銆?
 *
 * 鏇挎崲绛栫暐锛氬湪 onAttachedToWindow 涔嬪悗锛堟鏃?View 宸叉湁鐖跺鍣ㄥ拰娴嬮噺鍙傛暟锛夛紝
 *  - 闅愯棌骞跺帇缂╁師鐢垫睜瑙嗗浘鍒?0 瀹斤紙涓?remove锛岄伩鍏嶇郴缁熷啀寰€閲屽啓鏁版嵁鏃?NPE锛?
 *  - 鎶婅嚜瀹氫箟鍗＄墖鎻掑埌瀹冩梺杈癸紝骞惰闃呯數閲?鍏呯數鐘舵€?
 */
class BatteryFusionModule : XposedModule() {

    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        super.onPackageLoaded(param)
        if (param.packageName != TARGET_PACKAGE) return
        Diag.logger = { msg -> dbg(msg) }
        dbg("package loaded: ${param.packageName}")

        val cl = param.defaultClassLoader
        val klass = runCatching {
            Class.forName(STAT_BATTERY_VIEW, false, cl)
        }.getOrNull() ?: run {
            dbg("StatBatteryMeterView not found, abort")
            return
        }

        hookBindViewModel(klass)
        hookAttach(klass)
        hookDarkChanged(klass)
        hookSetVisibility()
    }

    /**
     * 拦住已被我们隐藏的原生状态栏图标被系统改回可见。
     *
     * 实测：网速（NetworkSpeedView）每秒被系统写一次 setVisibility(VISIBLE)，
     * 所以光靠定时重压会每秒闪一下（日志里持续看到 vis:NetworkSpeedView 被改回去）。
     * 直接 hook View.setVisibility：已标记的 view 一律按 GONE 处理。
     *
     * 只影响被 BatteryRenderer 标记过的 view，全局误伤风险很低。
     */
    private fun hookSetVisibility() {
        val method = runCatching {
            View::class.java.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType)
        }.getOrNull() ?: run {
            dbg("View.setVisibility not found, skip")
            return
        }
        dbg("hooking View.setVisibility")

        hook(method).intercept { chain ->
            val self = chain.getThisObject() as? View
            val arg = chain.getArg(0) as? Int ?: 0
            if (self != null && arg != View.GONE && BatteryRenderer.isForcedGone(self)) {
                // 吞掉 VISIBLE/INVISIBLE：已标记的图标永远保持 GONE
                return@intercept chain.proceed(arrayOf(View.GONE))
            }
            chain.proceed()
        }
    }

    /** bindViewModel 浼氭妸 batteryLevel / chargeState 濉炶繘瑙嗗浘瀛楁锛屾垜浠€熸鎷垮埌鏁版嵁銆?*/
    private fun hookBindViewModel(klass: Class<*>) {
        val method = klass.declaredMethods.firstOrNull {
            it.name == "bindViewModel" && it.parameterTypes.size == 1
        } ?: run {
            dbg("bindViewModel not found")
            return
        }
        method.isAccessible = true
        dbg("hooking ${method.name}(${method.parameterTypes.joinToString { it.name }})")

        hook(method).intercept { chain ->
            val result = chain.proceed()
            val view = chain.getThisObject() as? View
            if (view != null) {
                runCatching {
                    val vm = chain.getArg(0)
                    if (vm != null) {
                        BatteryDataSource.remember(view, vm)
                    }
                }.onFailure { dbg("bindViewModel post hook failed: $it") }
                runCatching { BatteryRenderer.onBind(view) }
                    .onFailure { dbg("renderer failed: $it") }
            }
            result
        }
    }

    /** onAttachedToWindow 是视图进入窗口树的时刻，此时插入自定义视图最安全。 */
    private fun hookAttach(klass: Class<*>) {
        // onAttachedToWindow 可能声明在 BaseBatteryMeterView 或更上层，沿继承链找
        var method: java.lang.reflect.Method? = null
        var cur: Class<*>? = klass
        while (cur != null && cur != Any::class.java && cur != View::class.java) {
            method = runCatching { cur!!.getDeclaredMethod("onAttachedToWindow") }.getOrNull()
            if (method != null) break
            cur = cur.superclass
        }
        if (method == null) {
            // 兜底：直接用 View 的（但 hook 公共基类方法对所有 View 生效，代价大，所以放弃）
            dbg("onAttachedToWindow not found in chain, skip attach hook")
            return
        }

        val m = method
        m.isAccessible = true
        dbg("hooking ${m.name} declared by ${m.declaringClass.simpleName}")
        hook(m).intercept { chain ->
            val self = chain.getThisObject() as? View
            // 在 proceed() 之前就接管：super.onAttachedToWindow() 之后系统会立即遍历布局，
            // 若等到之后才隐藏，系统可能已经按旧状态排完版。
            if (self != null && self.javaClass.name == BatteryFusionModule.STAT_BATTERY_VIEW) {
                runCatching { BatteryRenderer.onAttached(self) }
                    .onFailure { dbg("onAttached failed: $it") }
            }
            val result = chain.proceed()
            if (self != null && self.javaClass.name == BatteryFusionModule.STAT_BATTERY_VIEW) {
                // proceed 之后再压一次，防止系统把它改回去
                runCatching { BatteryRenderer.rehide(self) }
                    .onFailure { dbg("rehide failed: $it") }
            }
            result
        }
    }

    /** onDarkChanged 浼犲叆浜?鏆楀己搴︼紝閫忎紶缁欒嚜瀹氫箟瑙嗗浘銆?*/
    private fun hookDarkChanged(klass: Class<*>) {
        val method = klass.declaredMethods.firstOrNull { it.name == "onDarkChanged" } ?: run {
            dbg("onDarkChanged not found")
            return
        }
        method.isAccessible = true
        dbg("hooking ${method.name}")

        hook(method).intercept { chain ->
            val result = chain.proceed()
            val view = chain.getThisObject() as? View ?: return@intercept result
            runCatching {
                // onDarkChanged(Rect, float, int) -> 绗簩涓弬鏁版槸 intensity
                val intensity = chain.getArgs().getOrNull(1) as? Float ?: 0f
                BatteryRenderer.onDarkChanged(view, intensity)
            }.onFailure { dbg("onDarkChanged failed: $it") }
            result
        }
    }

    private fun dbg(msg: String) {
        // 鐢?tag 鍓嶇紑閬垮厤鍜屽熀绫?log 閲嶈浇姝т箟
        runCatching { log(android.util.Log.DEBUG, TAG, msg) }
            .onFailure { println("[$TAG] $msg") }
    }

    companion object {
        const val TARGET_PACKAGE = "com.android.systemui"
        const val STAT_BATTERY_VIEW =
            "com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView"
    }
}
