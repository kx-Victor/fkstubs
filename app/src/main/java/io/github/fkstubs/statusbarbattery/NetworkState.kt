package io.github.fkstubs.statusbarbattery

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager

/**
 * 主动求值的「网络制式 + 信号等级」。
 *
 * 不走 TelephonyCallback：SystemUI 进程里那个回调不一定能注册成功，
 * 而且无 SIM 卡时根本没有信号变化事件，会把顶部那一行永远留在空串状态。
 * 这里每次调用直接读系统当前值，由调用方按固定间隔轮询。
 */
internal object NetworkState {

    data class Result(val type: String, val level: Int)

    @SuppressLint("MissingPermission")
    fun current(context: Context): Result {
        val type = networkType(context)
        val level = signalLevel(context)
        return Result(type, level)
    }

    /** 只要网络制式文本。 */
    fun currentType(context: Context): String = networkType(context)

    /** Wi-Fi 优先，其次看蜂窝制式。 */
    private fun networkType(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return "Wi-Fi"
        }

        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return "--"
        val nt = runCatching {
            @Suppress("DEPRECATION")
            tm.dataNetworkType
        }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)

        return when (nt) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GPRS -> "2G"
            TelephonyManager.NETWORK_TYPE_UNKNOWN -> "--"
            else -> "4G"
        }
    }

    /**
     * 信号等级。系统 API 的 [TelephonyManager.getSignalStrength] 返回的
     * SignalStrength.level 是 0..4（部分 5 格机型是 0..5），
     * 映射到卡片上的 5 个点。
     */
    @SuppressLint("MissingPermission")
    private fun signalLevel(context: Context): Int {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return 0
        val raw = runCatching { tm.signalStrength?.level ?: 0 }.getOrDefault(0)
        return when {
            raw <= 0 -> 0
            raw == 1 -> 2
            raw == 2 -> 3
            raw == 3 -> 4
            else -> 5
        }
    }
}
