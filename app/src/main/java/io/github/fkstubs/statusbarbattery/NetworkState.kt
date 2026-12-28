package io.github.fkstubs.statusbarbattery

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

    /** 只要网络制式文本。 */
    fun currentType(context: Context): String = networkType(context)

    /**
     * 当前是否「联网」：Wi-Fi 已连接，或者移动数据已开启。
     *
     * 不联网时卡片底部就不显示网速（用户要求）。
     *
     * 判据用 ConnectivityManager 当前的默认网络：
     *  - Wi-Fi 传输 → 算联网
     *  - 蜂窝传输   → 算联网
     * 不提 NET_CAPABILITY_VALIDATED：内网 Wi-Fi 也连上了 Wi-Fi，
     * 用户还是想看网速的（只是上不了外网）。
     */
    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val net = runCatching { cm.activeNetwork }.getOrNull() ?: return false
        val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull() ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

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
}
