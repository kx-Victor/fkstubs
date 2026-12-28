package io.github.fkstubs.statusbarbattery

import android.net.TrafficStats

/**
 * 兜底用的网速采样（只有在读不到系统的网速值时才会走到这里）。
 *
 * 算法**对齐系统**（反编译 OplusNetworkSpeedControllerExImpl 得到）：
 *   bytes = TrafficStats.getTotalRxBytes() + getTotalTxBytes()
 *           - TrafficStats.getRxBytes("lo") - TrafficStats.getTxBytes("lo")
 *   speed = Δbytes / Δt   （系统每 4s 采一次）
 *
 * 之前漏了「扣掉 lo（回环）」这两项 —— 下载/本地回环流量一多，
 * 总字节数被 lo 的抖动搅乱，就会出现 0.00KB/S。
 *
 * 格式也跟系统的 NetworkSpeedView 对齐：单位大写、KB/S 这种写法。
 */
internal object NetworkSpeed {

    private const val LOOPBACK = "lo"

    private var lastTotal = -1L
    private var lastTime = 0L

    fun sample(): String {
        val total = totalBytes()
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

    /** 总收发字节减掉回环接口，和系统 getTotalByte() 一致。 */
    private fun totalBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val total = rx + tx
        if (total < 0L) return -1L
        val loRx = TrafficStats.getRxBytes(LOOPBACK)
        val loTx = TrafficStats.getTxBytes(LOOPBACK)
        val lo = (if (loRx > 0L) loRx else 0L) + (if (loTx > 0L) loTx else 0L)
        val result = total - lo
        return if (result > 0L) result else 0L
    }

    private fun format(bytesPerSec: Double): String {
        val kb = bytesPerSec / 1024.0
        return when {
            kb >= 1024.0 * 1024.0 -> "%.1fGB/S".format(kb / 1024.0 / 1024.0)
            kb >= 1024.0 -> "%.1fMB/S".format(kb / 1024.0)
            kb >= 100.0 -> "%.0fKB/S".format(kb)
            else -> "%.2fKB/S".format(kb)
        }
    }
}
