package io.github.fkstubs.statusbarbattery

import android.content.Context
import android.graphics.drawable.Drawable
import java.util.concurrent.ConcurrentHashMap

/**
 * 从 SystemUI 的包资源里拿系统自带图标。
 *
 * 模块跑在 SystemUI 进程里，context 就是 SystemUI 的，
 * 所以直接按名字查 com.android.systemui 的 drawable 即可，
 * 不用编译期依赖 SystemUI 的 R 类。
 */
internal object SystemDrawables {

    private const val SYSTEMUI_PKG = "com.android.systemui"
    private val cache = ConcurrentHashMap<String, Drawable?>()

    fun wifiIcon(context: Context, name: String): Drawable? = get(context, name)

    private fun get(context: Context, name: String): Drawable? {
        cache[name]?.let { return it }

        val res = context.resources
        val id = runCatching {
            res.getIdentifier(name, "drawable", SYSTEMUI_PKG)
        }.getOrDefault(0)
        if (id == 0) {
            cache[name] = null
            return null
        }

        val d = runCatching { res.getDrawable(id, context.theme) }.getOrNull()
        cache[name] = d
        return d
    }
}
