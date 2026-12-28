package io.github.fkstubs.statusbarbattery

/**
 * 胶囊卡片的可自定义尺寸。
 *
 * 所有数值都是 dp（原始单位），绘制时乘 density。
 * 每个项都有一个上限，防止用户调得把状态栏撑爆。
 */
data class BatteryStyleConfig(
    /** 网络制式字号 */
    val networkTypeSize: Float = DEFAULT_NETWORK_TYPE_SIZE,
    /** 网速字号 */
    val speedSize: Float = DEFAULT_SPEED_SIZE,
    /** 信号格整体高度 */
    val signalHeight: Float = DEFAULT_SIGNAL_HEIGHT,
    /** 电量数字字号 */
    val batteryNumberSize: Float = DEFAULT_BATTERY_NUMBER_SIZE,
    /** 整个胶囊的高度 */
    val pillHeight: Float = DEFAULT_PILL_HEIGHT,
    /** 整个胶囊的宽度（0 = 自适应内容） */
    val pillWidth: Float = DEFAULT_PILL_WIDTH,
    /** 网络制式水平偏移（dp，正=右） */
    val networkOffsetX: Float = DEFAULT_OFFSET,
    /** 网络制式垂直偏移（dp，正=下） */
    val networkOffsetY: Float = DEFAULT_OFFSET,
    /** 整个胶囊水平移动（dp，正=右，映射为左右 margin） */
    val pillOffsetX: Float = DEFAULT_OFFSET,
    /** 整个胶囊垂直偏移（dp，正=下） */
    val pillOffsetY: Float = DEFAULT_OFFSET,
    /** 网速水平偏移（dp，正=右） */
    val speedOffsetX: Float = DEFAULT_OFFSET,
    /** 网速垂直偏移（dp，正=下） */
    val speedOffsetY: Float = DEFAULT_OFFSET,
    /** 电量数字水平偏移（dp，正=右） */
    val numberOffsetX: Float = DEFAULT_OFFSET,
    /** 电量数字垂直偏移（dp，正=下） */
    val numberOffsetY: Float = DEFAULT_OFFSET,
    /** 信号格水平偏移（dp，正=右） */
    val signalOffsetX: Float = DEFAULT_OFFSET,
    /** 信号格垂直偏移（dp，正=下） */
    val signalOffsetY: Float = DEFAULT_OFFSET,

    // ---- 各元素是否显示（用户可在设置里关掉）----
    /** 是否显示网络制式（含 Wi-Fi 图标） */
    val showNetworkType: Boolean = DEFAULT_SHOW,
    /** 是否显示信号格 */
    val showSignal: Boolean = DEFAULT_SHOW,
    /** 是否显示电量数字 */
    val showBatteryNumber: Boolean = DEFAULT_SHOW,
    /** 是否显示网速 */
    val showSpeed: Boolean = DEFAULT_SHOW,
) {

    /** 把越界值夹回合法范围，避免外部传入脏数据撑爆状态栏。 */
    fun clamped(): BatteryStyleConfig = BatteryStyleConfig(
        networkTypeSize = networkTypeSize.coerceIn(MIN_TEXT, MAX_NETWORK_TYPE_SIZE),
        speedSize = speedSize.coerceIn(MIN_TEXT, MAX_SPEED_SIZE),
        signalHeight = signalHeight.coerceIn(MIN_SIGNAL, MAX_SIGNAL_HEIGHT),
        batteryNumberSize = batteryNumberSize.coerceIn(MIN_TEXT, MAX_BATTERY_NUMBER_SIZE),
        pillHeight = pillHeight.coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT),
        pillWidth = pillWidth.coerceIn(0f, MAX_PILL_WIDTH),
        networkOffsetX = networkOffsetX.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        networkOffsetY = networkOffsetY.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        pillOffsetX = pillOffsetX.coerceIn(MIN_OFFSET, MAX_PILL_OFFSET),
        pillOffsetY = pillOffsetY.coerceIn(MIN_OFFSET, MAX_PILL_OFFSET),
        speedOffsetX = speedOffsetX.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        speedOffsetY = speedOffsetY.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        numberOffsetX = numberOffsetX.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        numberOffsetY = numberOffsetY.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        signalOffsetX = signalOffsetX.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        signalOffsetY = signalOffsetY.coerceIn(MIN_OFFSET, MAX_NETWORK_OFFSET),
        // 开关类不做范围夹紧（本来就是 Boolean）
        showNetworkType = showNetworkType,
        showSignal = showSignal,
        showBatteryNumber = showBatteryNumber,
        showSpeed = showSpeed,
    )

    companion object {
        // ---- 默认值（保持和之前的硬编码一致） ----
        const val DEFAULT_NETWORK_TYPE_SIZE = 5.2f
        const val DEFAULT_SPEED_SIZE = 5.4f
        const val DEFAULT_SIGNAL_HEIGHT = 6.5f
        const val DEFAULT_BATTERY_NUMBER_SIZE = 10.5f
        const val DEFAULT_PILL_HEIGHT = 20f
        const val DEFAULT_PILL_WIDTH = 0f
        const val DEFAULT_OFFSET = 0f
        const val DEFAULT_SHOW = true

        // ---- 上限 / 下限 ----
        const val MIN_TEXT = 1f
        const val MIN_SIGNAL = 1f
        const val MIN_PILL_HEIGHT = 8f
        const val MIN_PILL_WIDTH = 0f
        const val MIN_OFFSET = -30f

        /** 上限：字号不能大到把 20dp 的胶囊撑爆 */
        const val MAX_NETWORK_TYPE_SIZE = 16f
        const val MAX_SPEED_SIZE = 16f
        const val MAX_BATTERY_NUMBER_SIZE = 30f
        const val MAX_SIGNAL_HEIGHT = 20f
        /** 胶囊高度上限（状态栏本身约 24~28dp） */
        const val MAX_PILL_HEIGHT = 40f
        /** 胶囊宽度上限（状态栏右侧空间有限） */
        const val MAX_PILL_WIDTH = 120f
        /** 制式偏移上限（dp） */
        const val MAX_NETWORK_OFFSET = 30f
        /** 胶囊左右平移上限（dp） */
        const val MAX_PILL_OFFSET = 40f

        val DEFAULT = BatteryStyleConfig()
    }
}
