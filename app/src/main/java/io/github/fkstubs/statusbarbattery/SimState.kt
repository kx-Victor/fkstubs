package io.github.fkstubs.statusbarbattery

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

/**
 * 两张卡的信号状态。
 *
 * 规则（用户要求）：
 *  - 左侧：当前正在使用移动数据的那张卡
 *  - 右侧：另一张卡
 *  - 没插卡的槽位不画（hasXxxSim = false）
 */
internal object SimState {

    data class Result(
        val hasLeftSim: Boolean,
        val leftSignal: Int,
        val hasRightSim: Boolean,
        val rightSignal: Int,
    ) {
        companion object {
            val EMPTY = Result(false, 0, false, 0)
        }
    }

    @SuppressLint("MissingPermission")
    fun current(context: Context): Result {
        val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            ?: return Result.EMPTY
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return Result.EMPTY

        val active = runCatching {
            sm.activeSubscriptionInfoList
        }.getOrNull().orEmpty()

        if (active.isEmpty()) return Result.EMPTY

        // 当前默认数据卡 subId
        val dataSubId = runCatching {
            SubscriptionManager.getDefaultDataSubscriptionId()
        }.getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)

        // 数据卡优先放左边；如果拿不到默认数据卡，就按 slot 顺序放
        val dataSub = active.firstOrNull { it.subscriptionId == dataSubId }
            ?: active.firstOrNull()
        val otherSub = active.firstOrNull { it.subscriptionId != dataSub?.subscriptionId }

        val leftSignal = dataSub?.let { signalLevelFor(tm, it.subscriptionId) } ?: 0
        val rightSignal = otherSub?.let { signalLevelFor(tm, it.subscriptionId) } ?: 0

        return Result(
            hasLeftSim = dataSub != null,
            leftSignal = leftSignal,
            hasRightSim = otherSub != null,
            rightSignal = rightSignal,
        )
    }

    /** 取某个 subId 的信号等级，映射到 0..5（卡片上 4 根竖条的 5 档）。 */
    @SuppressLint("MissingPermission")
    private fun signalLevelFor(tm: TelephonyManager, subId: Int): Int {
        val raw = runCatching {
            tm.createForSubscriptionId(subId).signalStrength?.level
        }.getOrNull() ?: 0
        return when {
            raw <= 0 -> 0
            raw == 1 -> 1
            raw == 2 -> 2
            raw == 3 -> 3
            else -> 4
        }
    }
}
