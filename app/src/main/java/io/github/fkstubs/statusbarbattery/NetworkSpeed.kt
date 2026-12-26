package io.github.fkstubs.statusbarbattery

import android.net.TrafficStats

/**
 * 用 TrafficStats 取实时网速。
 *
 * 格式对齐系统现有网速：数字 + 单位（KB/S、MB/S），例如 "0.21KB/S"。
 * 单位自动升级，超过 1024 倍后改用 MB/S。
 */
internal object NetworkSpeed {

    private var lastTotal = -1L
    private var lastTime = 0L

    fun sample(): String {
        val total = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
        val now = System.currentTimeMillis()

        if (total < 0L) return "0KB/S"   // TrafficStats 不可用

        if (lastTotal < 0L || lastTime == 0L) {
            lastTotal = total
            lastTime = now
            return "0KB/S"
        }

        val dt = now - lastTime
        if (dt <= 0) return "0KB/S"

        val delta = (total - lastTotal).coerceAtLeast(0L)
        val bytesPerSec = delta * 1000.0 / dt
        lastTotal = total
        lastTime = now

        return format(bytesPerSec)
    }

    private fun format(bytesPerSec: Double): String {
        val kb = bytesPerSec / 1024.0
        return when {
            kb >= 1024.0 -> "%.1fMB/S".format(kb / 1024.0)
            kb >= 100.0 -> "%.0fKB/S".format(kb)
            else -> "%.2fKB/S".format(kb)
        }
    }
}
