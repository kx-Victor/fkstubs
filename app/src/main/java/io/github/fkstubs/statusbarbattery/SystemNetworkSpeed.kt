package io.github.fkstubs.statusbarbattery

import android.view.View
import android.widget.TextView
import java.util.Collections
import java.util.Locale

/**
 * 取「系统自己算好的」实时网速，而不是我们自己用 TrafficStats 瞎算。
 *
 * ColorOS 的链路（反编译 SystemUI 得到）：
 *   OplusNetworkSpeedControllerExImpl
 *     └ 每 4s 采一次 bytes/s = (总收发 - lo 收发增量) / Δt      <- 系统权威数字
 *       └ NetworkSpeedIconState.speedText (long, bytes/s)
 *         └ OplusIconController.setNetWorkSpeedIcon
 *           └ NetworkSpeedView.applyNetworkState(state)
 *               ├ mState = state.copy()                        <- 我们读它
 *               └ 把 speedText 格式化后塞进 mSpeedNumber + mSpeedUnit 两个 TextView
 *
 * 所以这里有两条读法，按可靠性排序：
 *  1) 直接读 NetworkSpeedView.mState.speedText（long，字节/秒）。
 *     —— 这是系统自己算的数字，跟系统网速图标永远一致。
 *  2) 退而读 mSpeedNumber / mSpeedUnit 两个 TextView 拼出的文本
 *     （这是系统自己格式化好的，直接可用，不用我们再算格式）。
 *  3) 再退一步，读系统那个内部格式化方法 getSpeedValue。
 *
 * 之前用 View.contentDescription 是错的：那拿到的是 "View.ContentCapture" 无障碍文案，
 * 不是网速 → 每天都判失败 → 退回 TrafficStats 自己算 → 下载时冒 0.00。
 *
 * 只在主线程读（TextView.text 不是线程安全的）。
 */
internal object SystemNetworkSpeed {

    /** 系统各个窗口（状态栏 / 锁屏 / 控制中心）各自的网速视图，弱引用。 */
    private val views = Collections.newSetFromMap(
        java.util.WeakHashMap<View, Boolean>(),
    )

    /** 类名像不像系统的网速视图。 */
    fun isSpeedView(v: View): Boolean =
        v.javaClass.name.contains("NetworkSpeed", ignoreCase = true)

    /** BatteryRenderer 扫描原生图标时登记。 */
    fun register(v: View) {
        views.add(v)
    }

    /**
     * 当前系统网速，例如 "0.21KB/S"。必须主线程调用。
     * 读不到返回 null（调用方退回自己的兜底采样）。
     */
    fun current(): String? {
        val list = views.toList()
        if (list.isEmpty()) return null
        for (v in list) {
            // 1) 首选：系统已经格式化好的文本（mSpeedNumber + mSpeedUnit）。
            //    这是系统自己写进 TextView 的，数字 / 单位 / 小数位跟网速图标逐字一致。
            val text = runCatching { textFromChildViews(v) }.getOrNull()
            if (!text.isNullOrBlank() && !isZeroText(text)) return text
            // 2) 次选：读系统状态对象里的 speedText（long bytes/s）再格式化
            val bytesPerSec = runCatching { speedBytes(v) }.getOrNull()
            if (bytesPerSec != null && bytesPerSec > 0L) return format(bytesPerSec)
        }
        return null
    }

    /** 系统给的 "0" / "0.00KB/S" 这类零值文本，不算有效读数。 */
    private fun isZeroText(text: String): Boolean {
        val d = text.removeSuffix("KB/S").removeSuffix("MB/S").removeSuffix("B/S")
            .removeSuffix("GB/S").removeSuffix("TB/S").trim()
        return d.toDoubleOrNull()?.let { it <= 0.0 } ?: true
    }

    /** 诊断用：把候选视图的类名和读到的值打出来。 */
    fun describe(): String {
        val list = views.toList()
        if (list.isEmpty()) return "no speed view registered"
        return list.joinToString { v ->
            val s = runCatching { speedBytes(v) }.getOrNull()
            val t = runCatching { textFromChildViews(v) }.getOrNull()
            "${v.javaClass.simpleName}@${System.identityHashCode(v)}=$s|$t"
        }
    }

    // ------------------------------------------------------------------ 读系统值

    /** 从 NetworkSpeedView.mState.speedText 读 bytes/s。读不到返回 null。 */
    private fun speedBytes(v: View): Long? {
        val state = readField(v, "mState") ?: return null
        val speed = readField(state, "speedText") as? Long ?: return null
        return speed
    }

    /**
     * 拿网速文本。
     *
     * 先用字段名（mSpeedNumber + mSpeedUnit，旧 ColorOS 如此）；
     * 拿不到就遍历子 View 找 TextView（新版 ColorOS 字段名可能不同）。
     */
    private fun textFromChildViews(v: View): String? {
        // 1) 按字段名取
        val num = (readField(v, "mSpeedNumber") as? TextView)?.text?.toString()
        val unit = (readField(v, "mSpeedUnit") as? TextView)?.text?.toString()
        if (!num.isNullOrBlank()) {
            return num + (unit?.takeIf { it.isNotBlank() } ?: "")
        }

        // 2) 遍历子 View 找 TextView（不依赖字段名）
        val texts = ArrayList<String>()
        fun collect(x: View) {
            if (x is TextView) {
                val t = x.text?.toString()
                if (!t.isNullOrBlank()) texts.add(t.trim())
            }
            if (x is android.view.ViewGroup) {
                for (i in 0 until x.childCount) collect(x.getChildAt(i))
            }
        }
        collect(v)
        if (texts.isEmpty()) return null
        return texts.joinToString("")
    }

    private fun readField(obj: Any, name: String): Any? {
        var c: Class<*>? = obj.javaClass
        while (c != null && c != Any::class.java) {
            val f = runCatching { c!!.getDeclaredField(name) }.getOrNull()
            if (f != null) {
                runCatching { f.isAccessible = true }
                return runCatching { f.get(obj) }.getOrNull()
            }
            c = c.superclass
        }
        return null
    }

    // ------------------------------------------------------------------ 格式化规则

    /**
     * 复刻 NetworkSpeedView.applyNetworkState 的格式化（从字节码逐条对）。
     *
     *  1) speed < 0 或 speed > 1024^5 * 1000  → 走“零”分支（显示 0）
     *     否则：
     *       a. getSpeedValue(speed) → "数字 单位"，用空格 split
     *       b. 若单位 == "B/s" → 数字 / 1000，单位改成 KB/s
     *       c. DecimalFormat("##0.00", CHINA)，RoundingMode.HALF_UP
     *       d. 数值 >= 100 时只取前 3 个字符（如 "12.3"），否则前 4 个（如 "0.21"）
     *       e. 单位 toUpperCase()
     *
     * getSpeedValue 的进位是 1024（B/s → KB/s → MB/s → ...）。
     *
     * 关键：**小值（< 1024）也走 getSpeedValue，得到 "N B/s"，再除 1000 →
     * "0.xxKB/S"。之前我把 <1024 直接写死 "0KB/S" —— 那就是下载时冒 0.00 的元凶。
     */
    private fun format(speed: Long): String {
        if (speed <= 0L) return "0KB/S"
        val max = Math.pow(1024.0, 5.0) * 1000.0
        if (speed.toDouble() > max) return "0KB/S"

        // a. getSpeedValue：1024 进位
        var value = speed.toDouble()
        var idx = 0
        val units = arrayOf("B/s", "KB/s", "MB/s", "GB/s", "TB/s")
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        var unit = units[idx]

        // b. 系统对 B/s 特殊处理：除 1000，单位换成 KB/s
        if (unit == "B/s") {
            value /= 1000.0
            unit = "KB/s"
        }

        // c/d. 格式化 + 按位数截断
        val formatted = java.math.BigDecimal(value)
            .setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
        val num = if (value >= 100.0) formatted.take(3) else formatted.take(4)

        // e. 单位大写
        return num + unit.uppercase(Locale.ROOT)
    }
}
