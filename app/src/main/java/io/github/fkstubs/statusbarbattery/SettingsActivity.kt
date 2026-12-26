package io.github.fkstubs.statusbarbattery

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * 尺寸设置界面。
 *
 * 按「元素」分组，每组包含：
 *  - 该元素的大小参数
 *  - 上下左右偏移（左右用 ＋/－ 按钮，上下用滑块）
 *
 * 五个分组：网络制式 / 信号格 / 电量数字 / 网速 / 胶囊。
 * 顶部有实时预览胶囊。改动立刻写进 ContentProvider，
 * SystemUI 里的模块通过 ContentObserver 拿到新值重绘。
 */
class SettingsActivity : Activity() {

    private lateinit var preview: BracketBatteryView

    /** 所有可调项的统一描述，供「恢复默认」把控件推回默认值。 */
    private val allControls = mutableListOf<() -> Unit>()

    private var config = BatteryStyleConfig.DEFAULT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = StyleConfigProvider.load(this)

        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        scroll.addView(root)

        root.addView(title(  "实时预览"))
        preview = BracketBatteryView(this).apply {
            // 给点示例数据，方便比划尺寸
            networkType = "5G"
            batteryLevel = 34
            hasLeftSim = true
            leftSignal = 4
            hasRightSim = true
            rightSignal = 2
            networkSpeedText = "2.1MB/S"
            darkIntensity = 0f
        }
        val previewWrap = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0B1020"))
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(preview)
        }
        root.addView(previewWrap, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(20)
        })

        addGroups(root)

        // 重置按钮
        root.addView(TextView(this).apply {
            text = "恢复默认"
            setPadding(0, dp(16), 0, dp(24))
            setOnClickListener {
                config = BatteryStyleConfig.DEFAULT
                StyleConfigProvider.save(this@SettingsActivity, config)
                allControls.forEach { it.invoke() }
                applyToPreview()
            }
        })

        setContentView(scroll)
        applyToPreview()
    }

    // ---------------------------------------------------------------- 分组

    private fun addGroups(root: LinearLayout) {
        // ---- 网络制式 ----
        group(root, "网络制式") {
            sizeSlider(root, "字号", config.networkTypeSize,
                BatteryStyleConfig.MIN_TEXT, BatteryStyleConfig.MAX_NETWORK_TYPE_SIZE,
                StyleConfigProvider.KEY_NETWORK_TYPE_SIZE,
                get = { config.networkTypeSize },
                set = { config = config.copy(networkTypeSize = it) })

            offsetButtons(root, "上下偏移（正=下）", config.networkOffsetY,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.networkOffsetY },
                set = { config = config.copy(networkOffsetY = it) })

            offsetButtons(root, "左右偏移", config.networkOffsetX,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.networkOffsetX },
                set = { config = config.copy(networkOffsetX = it) })
        }

        // ---- 信号格 ----
        group(root, "信号格") {
            sizeSlider(root, "高度", config.signalHeight,
                BatteryStyleConfig.MIN_SIGNAL, BatteryStyleConfig.MAX_SIGNAL_HEIGHT,
                StyleConfigProvider.KEY_SIGNAL_HEIGHT,
                get = { config.signalHeight },
                set = { config = config.copy(signalHeight = it) })

            offsetButtons(root, "上下偏移（正=下）", config.signalOffsetY,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.signalOffsetY },
                set = { config = config.copy(signalOffsetY = it) })

            offsetButtons(root, "左右偏移", config.signalOffsetX,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.signalOffsetX },
                set = { config = config.copy(signalOffsetX = it) })
        }

        // ---- 电量数字 ----
        group(root, "电量数字") {
            sizeSlider(root, "字号", config.batteryNumberSize,
                BatteryStyleConfig.MIN_TEXT, BatteryStyleConfig.MAX_BATTERY_NUMBER_SIZE,
                StyleConfigProvider.KEY_BATTERY_NUMBER_SIZE,
                get = { config.batteryNumberSize },
                set = { config = config.copy(batteryNumberSize = it) })

            offsetButtons(root, "上下偏移（正=下）", config.numberOffsetY,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.numberOffsetY },
                set = { config = config.copy(numberOffsetY = it) })

            offsetButtons(root, "左右偏移", config.numberOffsetX,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.numberOffsetX },
                set = { config = config.copy(numberOffsetX = it) })
        }

        // ---- 网速 ----
        group(root, "网速") {
            sizeSlider(root, "字号", config.speedSize,
                BatteryStyleConfig.MIN_TEXT, BatteryStyleConfig.MAX_SPEED_SIZE,
                StyleConfigProvider.KEY_SPEED_SIZE,
                get = { config.speedSize },
                set = { config = config.copy(speedSize = it) })

            offsetButtons(root, "上下偏移（正=下）", config.speedOffsetY,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.speedOffsetY },
                set = { config = config.copy(speedOffsetY = it) })

            offsetButtons(root, "左右偏移", config.speedOffsetX,
                BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.speedOffsetX },
                set = { config = config.copy(speedOffsetX = it) })
        }

        // ---- 胶囊 ----
        group(root, "胶囊") {
            sizeSlider(root, "高度", config.pillHeight,
                BatteryStyleConfig.MIN_PILL_HEIGHT, BatteryStyleConfig.MAX_PILL_HEIGHT,
                StyleConfigProvider.KEY_PILL_HEIGHT,
                get = { config.pillHeight },
                set = { config = config.copy(pillHeight = it) })

            sizeSlider(root, "宽度（0=自适应）", config.pillWidth,
                BatteryStyleConfig.MIN_PILL_WIDTH, BatteryStyleConfig.MAX_PILL_WIDTH,
                StyleConfigProvider.KEY_PILL_WIDTH,
                get = { config.pillWidth },
                set = { config = config.copy(pillWidth = it) })

            offsetButtons(root, "上下偏移（正=下）", config.pillOffsetY,
                BatteryStyleConfig.MAX_PILL_OFFSET,
                get = { config.pillOffsetY },
                set = { config = config.copy(pillOffsetY = it) })

            offsetButtons(root, "左右偏移", config.pillOffsetX,
                BatteryStyleConfig.MAX_PILL_OFFSET,
                get = { config.pillOffsetX },
                set = { config = config.copy(pillOffsetX = it) })
        }
    }

    /** 一个分组块：加个标题 + 分隔线，内容由 block 填充。 */
    private fun group(root: LinearLayout, name: String, block: () -> Unit) {
        root.addView(TextView(this).apply {
            text = name
            textSize = 17f
            setPadding(0, dp(18), 0, dp(6))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        root.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#33777777"))
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { bottomMargin = dp(4) })
        block()
    }

    // ---------------------------------------------------------------- 控件

    /**
     * 偏移类控件：用「－ 当前值 ＋」按钮，步进 0.5dp。
     *
     * 左右和上下都用同一套按钮，保持操作一致。
     */
    private fun offsetButtons(
        root: LinearLayout,
        label: String,
        initial: Float,
        limit: Float,
        get: () -> Float,
        set: (Float) -> Unit,
    ) {
        val ctx = this
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val valueText = TextView(ctx).apply {
            text = "%s  %.1f".format(label, initial)
            setPadding(0, dp(6), 0, dp(6))
        }
        row.addView(valueText, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        fun clamp(v: Float) = v.coerceIn(-limit, limit)
        fun apply(v: Float) {
            val c = clamp(v)
            set(c)
            valueText.text = "%s  %.1f".format(label, c)
            StyleConfigProvider.save(ctx, config)
            applyToPreview()
        }

        row.addView(button("－") { apply(get() - 0.5f) },
            LinearLayout.LayoutParams(dp(44), dp(36)))
        row.addView(button("＋") { apply(get() + 0.5f) },
            LinearLayout.LayoutParams(dp(44), dp(36)))

        root.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })

        // 供「恢复默认」把值推回默认 0
        allControls.add {
            valueText.text = "%s  %.1f".format(label, 0f)
        }
    }

    /** 尺寸类控件：「－ 当前值 ＋」，步进 0.1。 */
    private fun sizeSlider(
        root: LinearLayout,
        label: String,
        initial: Float,
        min: Float,
        max: Float,
        key: String,
        get: () -> Float,
        set: (Float) -> Unit,
    ) {
        val ctx = this
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val valueText = TextView(ctx).apply { text = "%s  %.1f".format(label, initial) }

        fun apply(v: Float) {
            val c = v.coerceIn(min, max)
            set(c)
            valueText.text = "%s  %.1f".format(label, c)
            StyleConfigProvider.save(ctx, config)
            applyToPreview()
        }

        row.addView(button("－") { apply(get() - 0.1f) },
            LinearLayout.LayoutParams(dp(44), dp(36)))
        row.addView(valueText, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button("＋") { apply(get() + 0.1f) },
            LinearLayout.LayoutParams(dp(44), dp(36)))

        root.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })

        allControls.add {
            valueText.text = "%s  %.1f".format(label, defaultOf(key))
        }
    }

    private fun button(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
        setBackgroundColor(Color.parseColor("#22777777"))
        setPadding(0, 0, 0, 0)
    }

    /** 取某个 key 的默认值，供「恢复默认」把控件推回默认值。 */
    private fun defaultOf(key: String): Float = when (key) {
        StyleConfigProvider.KEY_NETWORK_TYPE_SIZE -> BatteryStyleConfig.DEFAULT_NETWORK_TYPE_SIZE
        StyleConfigProvider.KEY_SPEED_SIZE -> BatteryStyleConfig.DEFAULT_SPEED_SIZE
        StyleConfigProvider.KEY_SIGNAL_HEIGHT -> BatteryStyleConfig.DEFAULT_SIGNAL_HEIGHT
        StyleConfigProvider.KEY_BATTERY_NUMBER_SIZE -> BatteryStyleConfig.DEFAULT_BATTERY_NUMBER_SIZE
        StyleConfigProvider.KEY_PILL_HEIGHT -> BatteryStyleConfig.DEFAULT_PILL_HEIGHT
        StyleConfigProvider.KEY_PILL_WIDTH -> BatteryStyleConfig.DEFAULT_PILL_WIDTH
        else -> 0f
    }

    private fun applyToPreview() {
        preview.styleConfig = config.clamped()
        preview.requestLayout()
        preview.invalidate()
    }

    private fun title(t: String): TextView = TextView(this).apply {
        text = t
        textSize = 16f
        setPadding(0, 0, 0, dp(8))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
