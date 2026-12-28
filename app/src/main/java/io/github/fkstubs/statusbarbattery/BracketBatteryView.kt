package io.github.fkstubs.statusbarbattery

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/**
 * 胶囊样式的状态栏电池卡片。
 *
 * 布局（左→右）：
 *
 *       4G           <- 网络制式（顶部小字）
 *   ▮▮  34  ▮▮       <- SIM1 信号 + 电量 + SIM2 信号
 *      0.7KB/S       <- 实时网速（底部小字）
 *
 * 其中 SIM 信号只在对应卡槽插卡时绘制：
 * 左侧 = 当前使用移动数据的那张卡，右侧 = 另一张卡。
 *
 * 所有字号/尺寸都来自 [styleConfig]，用户可在设置界面调节（带上限）。
 */
internal class BracketBatteryView(context: Context) : View(context) {

    // ---------------------------------------------------------------- 数据字段

    /** 网络制式：4G / 5G / Wi-Fi / -- */
    var networkType: String = ""
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 左侧（当前数据卡）信号等级 0..4；0 表示不显示信号 */
    var leftSignal: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 右侧（另一张卡）信号等级 0..4 */
    var rightSignal: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 左侧是否有卡（没有就不画该侧信号） */
    var hasLeftSim: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 右侧是否有卡 */
    var hasRightSim: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var batteryLevel: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var charging: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /**
     * 充电时胶囊的强调色（电量数字 + 信号 + 胶囊描边）。
     * 由系统算好的 chargeIconColor 透传过来；为 0 时用默认充电色。
     */
    var chargeColor: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var networkSpeedText: String = ""
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 是否联网（Wi-Fi 已连接 或 移动数据已开）。不联网就不画底部网速。 */
    var online: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 亮色/暗色状态栏下文字颜色会变化，由 onDarkChanged 驱动。 */
    var darkIntensity: Float = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** 尺寸配置。改了之后会自动重测 + 重绘。 */
    var styleConfig: BatteryStyleConfig = BatteryStyleConfig.DEFAULT
        set(value) {
            val c = value.clamped()
            if (field == c) return
            field = c
            requestLayout()
            invalidate()
        }

    // ---------------------------------------------------------------- 尺寸

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    // ---- 以下都是 dp 单位，随 styleConfig 变化 ----
    private val pillStrokeDp = 1.4f
    private val contentPadDp = 7f
    private val signalBoxWidthDp = 6f
    private val signalRodWidthDp = 1.3f
    private val signalRodGapDp = 0.7f

    private val pillHeight get() = dp(styleConfig.pillHeight)
    private val pillRadius get() = pillHeight / 2f
    private val pillStroke get() = dp(pillStrokeDp)
    private val contentPad get() = dp(contentPadDp)
    private val signalBoxWidth get() = dp(signalBoxWidthDp)
    private val signalRodWidth get() = dp(signalRodWidthDp)
    private val signalRodGap get() = dp(signalRodGapDp)
    private val signalRodMaxHeight get() = dp(styleConfig.signalHeight)

    // ---------------------------------------------------------------- 颜色

    private val textPrimary = Color.WHITE

    // ---------------------------------------------------------------- Paint

    private val numberPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
    }

    private val smallPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
    }

    private val pillPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }

    private val signalPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }

    private val boltPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }

    private val pillRect = RectF()

    // ---------------------------------------------------------------- 布局坐标

    /** 电量数字的基准 baseline（不含用户偏移）. */
    private val numberBaseBaseline get(): Float = pillHeight * 0.66f

    /** 电量数字的 baseline。整体上提，给底部网速留出安全间距。 */
    private val numberBaseline get(): Float =
        numberBaseBaseline + dp(styleConfig.numberOffsetY)

    /**
     * 信号格底边。
     *
     * 注意：基准是 [numberBaseBaseline]（**不含** numberOffsetY）——
     * 信号格和电量数字的上下偏移是独立的，不能互相绑定。
     */
    private val signalBaseline get(): Float =
        numberBaseBaseline - dp(styleConfig.batteryNumberSize * 0.16f) + dp(styleConfig.signalOffsetY)

    /**
     * 网速 baseline。
     *
     * 基准位置是胶囊下沿（pillHeight），再叠上用户配置的上下偏移 speedOffsetY。
     * 之前试过把它对齐到 signalBaseline，实测上移太多，所以回档到原来的表达。
     */
    private val speedBaseline get(): Float =
        pillHeight - dp(styleConfig.speedSize) * 0.32f + dp(styleConfig.speedOffsetY)

    /**
     * 网络制式绘制在左侧信号格正上方（类似系统原生的「制式在信号上方」样式）。
     * 如果左侧没插卡（没有信号格），就放在胶囊左端。
     *
     * 基准用 [numberBaseBaseline]（**不含** signalOffsetY / numberOffsetY）——
     * 网络制式的上下位置只由它自己的 networkOffsetY（canvas.translate）控制。
     */
    private val networkBaseline get(): Float =
        (numberBaseBaseline - dp(styleConfig.batteryNumberSize * 0.16f) - signalRodMaxHeight - dp(0.4f))
        .coerceAtLeast(dp(styleConfig.networkTypeSize) * 0.95f)

    /** 电量数字的水平偏移（px）。 */
    private val numberOffsetXPx get() = dp(styleConfig.numberOffsetX)

    /** 信号格的水平偏移（px）。 */
    private val signalOffsetXPx get() = dp(styleConfig.signalOffsetX)

    /** 网速的水平偏移（px）。 */
    private val speedOffsetXPx get() = dp(styleConfig.speedOffsetX)

    // ---------------------------------------------------------------- 测量

    /**
     * 测量用的内容宽度。
     *
     * 注意：**不能用实际内容**（batteryLevel / networkSpeedText / networkType 等）——
     * 状态栏、锁屏、控制中心 是三套独立的卡片，它们刷新到数据的时机不同，
     * 导致算出来的宽度不一样，看起来就是“锁屏和桌面胶囊大小不一样”。
     *
     * 这里改成用固定的占位文本算宽度：三套卡片在任何时刻量出来的尺寸都完全一致。
     * 占位文本取“最宽的那种”（如 100% / 999KB/S / Wi-Fi）以免内容被裁。
     */
    private fun contentWidth(): Float {
        val numberText = "100"
        val speedText = "999KB/S"
        // 固定用最宽的制式占位，不随当前是 5G/4G/Wi-Fi 变化 ——
        // 否则三套卡片同一时刻量出来的宽度还会差几像素。
        val netText = "Wi-Fi"

        numberPaint.textSize = dp(styleConfig.batteryNumberSize)
        val numW = numberPaint.measureText(numberText)

        smallPaint.textSize = dp(styleConfig.networkTypeSize)
        val netW = smallPaint.measureText(netText)

        smallPaint.textSize = dp(styleConfig.speedSize)
        val speedW = smallPaint.measureText(speedText)

        var w = maxOf(numW, maxOf(netW, speedW))
        // 信号格宽度固定按“两张卡都在”算，不随卡槽状态变
        w += signalBoxWidth + dp(1.5f)
        w += signalBoxWidth + dp(1.5f)

        // 网络制式 / Wi-Fi 图标左对齐到左侧信号格，可能比信号格宽，
        // 若超出左边缘则把胶囊再撑宽。
        // 同样固定按 Wi-Fi 图标宽（比文字宽）算，不随制式变。
        val signW = maxOf(netW, dp(styleConfig.networkTypeSize) * 1.05f * 1.35f)
        if (signW > signalBoxWidth) {
            w += signW - signalBoxWidth
        }
        return w
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val autoW = contentWidth() + contentPad * 2
        val w = if (styleConfig.pillWidth > 0f) dp(styleConfig.pillWidth) else autoW
        setMeasuredDimension(
            w.toInt().coerceAtLeast(dp(24f).toInt()) + paddingLeft + paddingRight,
            pillHeight.toInt() + paddingTop + paddingBottom,
        )
    }

    // ---------------------------------------------------------------- 绘制

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f

        // ---- 防烧屏：伪随机微小位移 ----
        //
        // 每 3 分钟在 0..2px 的圈里随机换一个偏移量，把“总是同一个像素”
        // 变成“轮流点亮”，让累计发光时间摄开。
        // 用 canvas.translate 而不是 View.translationX —— 后者已经被
        // BatteryRenderer 用来做胶囊整体左右平移了，会打架。
        //
        // 注：这个只是锦上添花（降风险，不能完全防烧屏），
        // 真正有效的是前一条（描边 alpha 从 200 降到 120）。
        val jitter = currentJitter()
        canvas.save()
        canvas.translate(jitter.first, jitter.second)

        // 亮底状态栏用深色字，暗底用浅色字；充电时用系统算好的充电色
        val onLight = darkIntensity > 0.5f
        val contentColor = if (onLight) Color.BLACK else textPrimary

        // 充电色：只作用于胶囊描边 + 电量数字，信号不变色。
        val chargeTint = if (charging) {
            if (chargeColor != 0) chargeColor else FALLBACK_CHARGE_COLOR
        } else {
            contentColor
        }

        drawPill(canvas, w, h, chargeTint)

        // 网络制式（及 Wi-Fi 图标）：按配置做上下左右偏移
        if (styleConfig.showNetworkType) {
            canvas.save()
            canvas.translate(dp(styleConfig.networkOffsetX), dp(styleConfig.networkOffsetY))
            drawNetworkType(canvas, cx, contentColor)
            canvas.restore()
        }

        if (styleConfig.showBatteryNumber) drawBatteryNumber(canvas, cx, chargeTint)
        // 信号格固定用状态栏内容色，不跟充电变色
        if (styleConfig.showSignal) drawSignals(canvas, cx, contentColor)
        if (styleConfig.showSpeed) drawSpeed(canvas, cx, contentColor)

        canvas.restore()
    }

    // ---- 防烧屏抖动状态 ----
    private var jitterX = 0f
    private var jitterY = 0f
    private var jitterStampMs = 0L

    /** 每 3 分钟重新投一次随机偏移（0 / 1 / 2 px）。 */
    private fun currentJitter(): Pair<Float, Float> {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - jitterStampMs > JITTER_PERIOD_MS) {
            jitterStampMs = now
            val rnd = jitterRandom
            // 随机偏移 0~2px（正方向，避免往左/往上被父容器裁）
            jitterX = rnd.nextInt(3).toFloat()
            jitterY = rnd.nextInt(3).toFloat()
            // 下一轮再画一次，让新偏移生效
            postInvalidateOnAnimation()
        }
        return jitterX to jitterY
    }

    private val jitterRandom = java.util.Random()

    /** 喷效周期：3 分钟。改小会稍微增加重绘频率，意义不大。 */
    private val JITTER_PERIOD_MS = 3 * 60 * 1000L


    private fun drawPill(canvas: Canvas, w: Float, h: Float, color: Int) {
        pillPaint.color = color
        // 描边是整块胶囊里唯一形状固定不变的像素（数字和网速都在变）。
        // 烧屏是“亮度 × 时间”的累积，压描边的不透明度就能直接、成比例地
        // 降低老化速度。从 200 降到 120（约 -40% 峰值亮度）。
        // 描边只是装饰，不影响可读性。
        pillPaint.alpha = 120
        pillPaint.strokeWidth = pillStroke
        val inset = pillStroke / 2f
        // 胶囊整体上下偏移（pillOffsetY）。平移只影响绘制，不参与测量。
        val dy = dp(styleConfig.pillOffsetY)
        pillRect.set(inset, inset + dy, w - inset, h - inset + dy)
        canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillPaint)
    }

    /**
     * 网络制式。
     * 对齐到左侧信号格的**左边缘**（左对齐），竖直位置在信号格上方；
     * 当络是 Wi-Fi 时，同一位置换成系统自带的 Wi-Fi 图标（按信号等级选图）。
     * 左侧没插卡时回到胶囊中心。
     */
    private fun drawNetworkType(canvas: Canvas, cx: Float, color: Int) {
        if (networkType == "Wi-Fi") {
            drawWifiIcon(canvas, cx, color)
            return
        }
        smallPaint.color = color
        smallPaint.textSize = dp(styleConfig.networkTypeSize)
        val leftEdge = if (hasLeftSim) leftSignalLeftEdge(cx) else cx - smallPaint.measureText(networkType.ifEmpty { "--" }) / 2f
        smallPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(networkType.ifEmpty { "--" }, leftEdge, networkBaseline, smallPaint)
        smallPaint.textAlign = Paint.Align.CENTER
    }

    /** Wi-Fi 图标：占据同一「网络制式」坑位，按信号等级选 ic_wifi_N。 */
    private fun drawWifiIcon(canvas: Canvas, cx: Float, color: Int) {
        val name = "ic_wifi_$wifiLevel"
        val icon = SystemDrawables.wifiIcon(context, name)
        if (icon == null) {
            // 拿不到系统图（比如在设置 App 进程预览），退回画文字
            smallPaint.color = color
            smallPaint.textSize = dp(styleConfig.networkTypeSize)
            smallPaint.textAlign = Paint.Align.LEFT
            val leftEdge = if (hasLeftSim) leftSignalLeftEdge(cx) else cx
            canvas.drawText("Wi-Fi", leftEdge, networkBaseline, smallPaint)
            smallPaint.textAlign = Paint.Align.CENTER
            return
        }

        // 图标高度用网络制式字号当基准，不撑破胶囊
        val h = dp(styleConfig.networkTypeSize) * 1.05f
        val w = (icon.intrinsicWidth.coerceAtLeast(1).toFloat() /
            icon.intrinsicHeight.coerceAtLeast(1).toFloat()) * h
        val leftEdge = if (hasLeftSim) leftSignalLeftEdge(cx) else cx - w / 2f
        val bottom = networkBaseline
        icon.setBounds(leftEdge.toInt(), (bottom - h).toInt(), (leftEdge + w).toInt(), bottom.toInt())
        icon.mutate()
        icon.colorFilter = android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN)
        icon.draw(canvas)
    }

    /** Wi-Fi 图标的等级 0..3，由信号等级折算。 */
    private val wifiLevel: Int
        get() = when {
            leftSignal <= 0 -> 0
            leftSignal == 1 -> 1
            leftSignal <= 3 -> 2
            else -> 3
        }

    /** 左侧信号格的左边缘（也是网络制式左对齐的基准）。 */
    private fun leftSignalLeftEdge(cx: Float): Float {
        numberPaint.textSize = dp(styleConfig.batteryNumberSize)
        val numW = numberPaint.measureText(batteryLevel.toString())
        val leftBoxRight = cx - numW / 2f - dp(1.5f)
        return leftBoxRight - signalBoxWidth
    }

    /** 中间：电量大字。 */
    private fun drawBatteryNumber(canvas: Canvas, cx: Float, color: Int) {
        numberPaint.color = color
        numberPaint.textSize = dp(styleConfig.batteryNumberSize)
        canvas.drawText(batteryLevel.toString(), cx + numberOffsetXPx, numberBaseline, numberPaint)

        if (charging) drawChargeBolt(canvas, cx, color)
    }

    /** 充电闪电：贴在数字右上角。 */
    private fun drawChargeBolt(canvas: Canvas, cx: Float, color: Int) {
        boltPaint.color = color
        numberPaint.textSize = dp(styleConfig.batteryNumberSize)
        val numW = numberPaint.measureText(batteryLevel.toString())
        val w = dp(styleConfig.batteryNumberSize * 0.10f)
        val h = dp(styleConfig.batteryNumberSize * 0.30f)
        // 闪电跟着数字一起走，否则数字一动它就“飘”在原位了
        val right = cx + numberOffsetXPx + numW / 2f + dp(1.6f)
        val top = numberBaseline - dp(styleConfig.batteryNumberSize * 0.72f)

        val path = android.graphics.Path()
        path.moveTo(right, top)
        path.lineTo(right - w, top + h * 0.52f)
        path.lineTo(right - w * 0.42f, top + h * 0.52f)
        path.lineTo(right - w * 0.9f, top + h)
        path.lineTo(right + w * 0.16f, top + h * 0.42f)
        path.lineTo(right - w * 0.3f, top + h * 0.42f)
        path.close()
        canvas.drawPath(path, boltPaint)
    }

    /**
     * 数字两侧的信号格。
     * 左侧 = SIM1（卡槽0），右侧 = SIM2（卡槽1）；没插卡就不画。
     *
     * 注意：信号格位置**不跟着数字的 numberOffsetX 走** ——
     * 两者各自独立受 signalOffsetX 控制（用户要求：电量和信号上下左右移动不绑定）。
     */
    private fun drawSignals(canvas: Canvas, cx: Float, color: Int) {
        numberPaint.textSize = dp(styleConfig.batteryNumberSize)
        val numW = numberPaint.measureText(batteryLevel.toString())

        val centerX = cx + signalOffsetXPx
        val leftBoxRight = centerX - numW / 2f - dp(1.5f)
        val rightBoxLeft = centerX + numW / 2f + dp(1.5f)

        if (hasLeftSim) {
            drawSignalBars(canvas, leftBoxRight - signalBoxWidth, leftBoxRight, color, leftSignal)
        }
        if (hasRightSim) {
            drawSignalBars(canvas, rightBoxLeft, rightBoxLeft + signalBoxWidth, color, rightSignal)
        }
    }

    /** 在 [left,right] 的盒子里画 4 根竖条，按 level(0..4) 点亮。 */
    private fun drawSignalBars(
        canvas: Canvas,
        left: Float,
        right: Float,
        color: Int,
        level: Int,
    ) {
        val bars = 4
        val gap = signalRodGap
        val rodW = signalRodWidth
        val totalW = bars * rodW + (bars - 1) * gap
        val startX = (left + right) / 2f - totalW / 2f
        // 信号格底边与数字底边对齐
        val baseline = signalBaseline

        for (i in 0 until bars) {
            val frac = (i + 1) / bars.toFloat()
            val rodH = signalRodMaxHeight * frac
            val x = startX + i * (rodW + gap)

            signalPaint.color = color
            signalPaint.alpha = if (i < level) 255 else 60

            canvas.drawRoundRect(
                x, baseline - rodH, x + rodW, baseline,
                rodW / 2f, rodW / 2f,
                signalPaint,
            )
        }
    }

    /** 底部：实时网速。未联网时不画（Wi-Fi 无连接 且 移动数据未开）。 */
    private fun drawSpeed(canvas: Canvas, cx: Float, color: Int) {
        if (!online) return
        smallPaint.color = color
        smallPaint.textSize = dp(styleConfig.speedSize)
        canvas.drawText(
            networkSpeedText.ifEmpty { "0KB/S" },
            cx + speedOffsetXPx,
            speedBaseline,
            smallPaint,
        )
    }

    override fun performClick(): Boolean = super.performClick()

    companion object {
        /** 拿不到系统的 chargeIconColor 时，充电用的默认色（系统快充蓝）。 */
        private val FALLBACK_CHARGE_COLOR = Color.parseColor("#0080FF")
    }
}
