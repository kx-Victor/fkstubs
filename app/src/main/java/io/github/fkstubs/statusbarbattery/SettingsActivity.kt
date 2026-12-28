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
            showSwitch(root, "显示",
                get = { config.showNetworkType },
                set = { config = config.copy(showNetworkType = it) })

            stepperRow(root, "字号", config.networkTypeSize,
                step = 0.1f,
                min = BatteryStyleConfig.MIN_TEXT, max = BatteryStyleConfig.MAX_NETWORK_TYPE_SIZE,
                get = { config.networkTypeSize },
                set = { config = config.copy(networkTypeSize = it) })

            stepperRow(root, "上下偏移（正=下）", config.networkOffsetY,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.networkOffsetY },
                set = { config = config.copy(networkOffsetY = it) })

            stepperRow(root, "左右偏移", config.networkOffsetX,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.networkOffsetX },
                set = { config = config.copy(networkOffsetX = it) })
        }

        // ---- 信号格 ----
        group(root, "信号格") {
            showSwitch(root, "显示",
                get = { config.showSignal },
                set = { config = config.copy(showSignal = it) })

            stepperRow(root, "高度", config.signalHeight,
                step = 0.1f,
                min = BatteryStyleConfig.MIN_SIGNAL, max = BatteryStyleConfig.MAX_SIGNAL_HEIGHT,
                get = { config.signalHeight },
                set = { config = config.copy(signalHeight = it) })

            stepperRow(root, "上下偏移（正=下）", config.signalOffsetY,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.signalOffsetY },
                set = { config = config.copy(signalOffsetY = it) })

            stepperRow(root, "左右偏移", config.signalOffsetX,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.signalOffsetX },
                set = { config = config.copy(signalOffsetX = it) })
        }

        // ---- 电量数字 ----
        group(root, "电量数字") {
            showSwitch(root, "显示",
                get = { config.showBatteryNumber },
                set = { config = config.copy(showBatteryNumber = it) })

            stepperRow(root, "字号", config.batteryNumberSize,
                step = 0.1f,
                min = BatteryStyleConfig.MIN_TEXT, max = BatteryStyleConfig.MAX_BATTERY_NUMBER_SIZE,
                get = { config.batteryNumberSize },
                set = { config = config.copy(batteryNumberSize = it) })

            stepperRow(root, "上下偏移（正=下）", config.numberOffsetY,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.numberOffsetY },
                set = { config = config.copy(numberOffsetY = it) })

            stepperRow(root, "左右偏移", config.numberOffsetX,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.numberOffsetX },
                set = { config = config.copy(numberOffsetX = it) })
        }

        // ---- 网速 ----
        group(root, "网速") {
            showSwitch(root, "显示",
                get = { config.showSpeed },
                set = { config = config.copy(showSpeed = it) })

            stepperRow(root, "字号", config.speedSize,
                step = 0.1f,
                min = BatteryStyleConfig.MIN_TEXT, max = BatteryStyleConfig.MAX_SPEED_SIZE,
                get = { config.speedSize },
                set = { config = config.copy(speedSize = it) })

            stepperRow(root, "上下偏移（正=下）", config.speedOffsetY,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.speedOffsetY },
                set = { config = config.copy(speedOffsetY = it) })

            stepperRow(root, "左右偏移", config.speedOffsetX,
                step = 0.5f, min = -BatteryStyleConfig.MAX_NETWORK_OFFSET,
                max = BatteryStyleConfig.MAX_NETWORK_OFFSET,
                get = { config.speedOffsetX },
                set = { config = config.copy(speedOffsetX = it) })
        }

        // ---- 胶囊 ----
        group(root, "胶囊") {
            stepperRow(root, "高度", config.pillHeight,
                step = 0.1f,
                min = BatteryStyleConfig.MIN_PILL_HEIGHT, max = BatteryStyleConfig.MAX_PILL_HEIGHT,
                get = { config.pillHeight },
                set = { config = config.copy(pillHeight = it) })

            stepperRow(root, "宽度（0=自适应）", config.pillWidth,
                step = 0.1f,
                min = BatteryStyleConfig.MIN_PILL_WIDTH, max = BatteryStyleConfig.MAX_PILL_WIDTH,
                get = { config.pillWidth },
                set = { config = config.copy(pillWidth = it) })

            stepperRow(root, "上下偏移（正=下）", config.pillOffsetY,
                step = 0.5f, min = -BatteryStyleConfig.MAX_PILL_OFFSET,
                max = BatteryStyleConfig.MAX_PILL_OFFSET,
                get = { config.pillOffsetY },
                set = { config = config.copy(pillOffsetY = it) })

            stepperRow(root, "左右偏移", config.pillOffsetX,
                step = 0.5f, min = -BatteryStyleConfig.MAX_PILL_OFFSET,
                max = BatteryStyleConfig.MAX_PILL_OFFSET,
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
     * 显示 / 隐藏开关：一行“标签  [开/关]”，点这一行切换。
     *
     * 用 TextView 做成一个紧凑的开关样式（不依赖 androidx SwitchCompat，
     * 这个模块没引 material 组件）。
     */
    private fun showSwitch(
        root: LinearLayout,
        label: String,
        get: () -> Boolean,
        set: (Boolean) -> Unit,
    ) {
        val ctx = this
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            isClickable = true
        }
        val nameView = TextView(ctx).apply { text = label }
        val stateView = TextView(ctx).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }

        fun refresh() {
            val on = get()
            stateView.text = if (on) "显示中" else "已隐藏"
            stateView.setBackgroundColor(
                if (on) Color.parseColor("#336699FF") else Color.parseColor("#33AAAAAA"))
        }

        row.setOnClickListener {
            set(!get())
            StyleConfigProvider.save(ctx, config)
            applyToPreview()
            refresh()
        }

        row.addView(nameView, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(stateView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        refresh()
        // 供「恢复默认」把显示状态推回刷新（config 那时已被设为 DEFAULT）
        allControls.add { refresh() }
    }

    /**
     * 统一的数值控件：「标签  当前值   － ＋」—— 从左到右依次是
     * 标签（占满剩余宽度）、数值、减、加。
     *
     * 之前两种控件排版不一致（一种 － 在左、一种 － 在右），现在统一成这一种。
     */
    private fun stepperRow(
        root: LinearLayout,
        label: String,
        initial: Float,
        step: Float,
        min: Float,
        max: Float,
        get: () -> Float,
        set: (Float) -> Unit,
    ) {
        val ctx = this
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // 标签 + 数值写在同一行："字号   5.0"
        val nameText = TextView(ctx).apply { text = label }
        val valueView = TextView(ctx).apply {
            text = "%.1f".format(initial)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            gravity = Gravity.CENTER_VERTICAL
        }

        fun refresh() {
            valueView.text = "%.1f".format(get())
        }
        fun apply(v: Float) {
            val c = v.coerceIn(min, max)
            set(c)
            refresh()
            StyleConfigProvider.save(ctx, config)
            applyToPreview()
        }

        row.addView(nameText, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(valueView, LinearLayout.LayoutParams(
            dp(64), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(button("－") { apply(get() - step) },
            LinearLayout.LayoutParams(dp(44), dp(36)))
        row.addView(button("＋") { apply(get() + step) },
            LinearLayout.LayoutParams(dp(44), dp(36)))

        root.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })

        // 供「恢复默认」把数值推回默认
        allControls.add { refresh() }
    }

    private fun button(text: String, onClick: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
        setBackgroundColor(Color.parseColor("#22777777"))
        setPadding(0, 0, 0, 0)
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
