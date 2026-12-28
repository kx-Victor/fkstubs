package io.github.fkstubs.statusbarbattery

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

/**
 * 两张卡的信号状态。
 *
 * 规则（用户要求）：
 *  - 左侧 = SIM1（物理卡槽 0），右侧 = SIM2（物理卡槽 1）
 *    —— 按卡槽位置，不按「谁是数据卡」排序
 *  - 有卡就画信号（哪怕没信号 —— 会画成全暗淡的 4 根）
 *  - 没插卡的槽位不画（hasXxxSim = false，那块留白）
 */
internal object SimState {

    // 卡片上画 4 根竖条，等级 0..4（4 = 满格）
    private const val MAX_LEVEL = 4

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

        // 按物理卡槽分左右：slotIndex 0 → 左（SIM1），1 → 右（SIM2）。
        val slot0 = active.firstOrNull { it.simSlotIndex == 0 }
        val slot1 = active.firstOrNull { it.simSlotIndex == 1 }

        // 兜底：拿不到 simSlotIndex（个别 ROM 返回 -1）就直接按列表顺序摆
        val noSlotInfo = slot0 == null && slot1 == null
        val leftSub = slot0 ?: if (noSlotInfo) active.getOrNull(0) else null
        val rightSub = slot1 ?: if (noSlotInfo) active.getOrNull(1) else null

        return Result(
            hasLeftSim = leftSub != null,
            leftSignal = leftSub?.let { signalLevelFor(tm, it.subscriptionId) } ?: 0,
            hasRightSim = rightSub != null,
            rightSignal = rightSub?.let { signalLevelFor(tm, it.subscriptionId) } ?: 0,
        )
    }

    /**
     * 取某个 subId 的信号等级，映射到 0..4（卡片上 4 根竖条）。
     * 0 = 有卡但完全没信号 → 4 根全淡；4 = 满格。
     */
    @SuppressLint("MissingPermission")
    private fun signalLevelFor(tm: TelephonyManager, subId: Int): Int {
        val raw = runCatching {
            tm.createForSubscriptionId(subId).signalStrength?.level
        }.getOrNull() ?: 0
        return raw.coerceIn(0, MAX_LEVEL)
    }
}
