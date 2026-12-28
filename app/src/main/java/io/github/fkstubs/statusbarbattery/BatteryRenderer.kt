package io.github.fkstubs.statusbarbattery

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 负责把 [BracketBatteryView] 挂进状态栏，并驱动它的数据。
 *
 * 生命周期：
 *  - onBind      -> 拿到新数据接口，刷新一次
 *  - onAttached  -> 第一次 attach 时构建自定义视图并隐藏原电池
 *  - onDarkChanged -> 响应亮暗色
 */
internal object BatteryRenderer {

    private const val TAG = "BatteryFusion"

    private val handler = Handler(Looper.getMainLooper())

    /** 每个 StatBatteryMeterView 对应一个自定义视图。 */
    private val viewByHost = java.util.WeakHashMap<View, BracketBatteryView>()
    private val attachedHosts = java.util.WeakHashMap<View, Boolean>()

    /** 所有活着的自定义视图（多个：状态栏 / 锁屏 / 亮屏后新建的都在这里）。 */
    private val allCustomViews = java.util.Collections.newSetFromMap(
        java.util.WeakHashMap<BracketBatteryView, Boolean>()
    )

    /** 所有已接管过的 host（用于周期重新扫描原生图标）。 */
    private val knownHosts = java.util.Collections.newSetFromMap(
        java.util.WeakHashMap<View, Boolean>()
    )

    /** 网速采样。改 1 秒一次，跟系统现有网速刷新率一致。 */
    private val speedExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "BatteryFusion-Speed").apply { isDaemon = true }
    }
    private val speedTaskStarted = AtomicBoolean(false)
    private var appContext: Context? = null
    /** 当前生效的尺寸配置。 */
    private var styleConfig: BatteryStyleConfig = BatteryStyleConfig.DEFAULT

    /** 上次打「读不到系统网速」日志的时间（秒），用于限流。 */
    private var lastSysSpeedMissLog = 0L

    /** 上一次显示的网速文本，用于在两路都拿不到有效值时沿用，避免冒死 0.00。 */
    private var lastSpeedText = ""

    /** 文本是不是零值（"0KB/S" / "0.00KB/S" 之类）。 */
    private fun isZeroSpeed(text: String): Boolean {
        val d = text.substringBefore('/').trim()
        return d.toDoubleOrNull()?.let { it <= 0.0 } ?: true
    }

    /** 读配置，失败就用当前缓存。 */
    private fun currentStyle(context: Context): BatteryStyleConfig {
        val cfg = runCatching { StyleConfigProvider.load(context) }.getOrElse {
            log("currentStyle load threw: $it")
            styleConfig
        }
        log("currentStyle pillWidth=${cfg.pillWidth} pillHeight=${cfg.pillHeight} num=${cfg.batteryNumberSize}")
        return cfg
    }

    /** 把配置推给所有现有的卡片。 */
    private fun applyStyle(cfg: BatteryStyleConfig) {
        styleConfig = cfg
        for (v in allCustomViews.toList()) {
            v.styleConfig = cfg
            applyPillMargin(v, cfg)
        }
    }

    /**
     * 胶囊整体左右平移。
     *
     * 注意：不能再用「leftMargin=off / rightMargin=-off」那套了 —— 状态栏右侧是
     * EndSideContentLayout，右 padding 很窄，leftMargin 会直接把卡片往右顶出父容器，
     * 结果胶囊右半截被裁掉，还和后面的蓝牙图标叠在一起。
     *
     * 这里改成 setTranslationX：只影响绘制位置，不参与测量，父容器宽度不变，
     * 也就不会被裁切。用 X 偏移（而非 padding/margin）后，视觉能力和原来一致。
     */
    private fun applyPillMargin(v: View, cfg: BatteryStyleConfig) {
        val offPx = (cfg.pillOffsetX * v.resources.displayMetrics.density)
        val lp = v.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            // 之前这里设过 margin，留个兜底：清掉，免得历史脏数据继续把卡片挤出边界
            if (lp.leftMargin != 0 || lp.rightMargin != 0) {
                lp.leftMargin = 0
                lp.rightMargin = 0
                v.requestLayout()
            }
        }
        v.translationX = offPx
    }

    // ------------------------------------------------------------------ 生命周期

    fun onBind(host: View) {
        val custom = viewByHost[host]
        if (custom == null) {
            // bindViewModel 时如果视图还没 attach（或 attach 时机错过），这里补一次
            ensureAttached(host)
            return
        }
        refresh(host, custom)
        // bindViewModel 每次都会走，是性价比最高的压回点：
        // 息屏/亮屏重建后系统会把原电池改回可见，这里立即再压下去。
        rehide(host)
    }

    fun onAttached(host: View) {
        ensureAttached(host)
    }

    /** 首次接管一个 StatBatteryMeterView；已接管过的只刷新数据。 */
    private fun ensureAttached(host: View) {
        val hot = host
        log("ensureAttached host=${hot.javaClass.simpleName}@${System.identityHashCode(hot)} parent=${
            hot.parent?.javaClass?.simpleName
        } already=${attachedHosts[hot]}")

        if (attachedHosts[host] == true) {
            viewByHost[host]?.let { custom ->
                refresh(host, custom)
                rehide(host)
            }
            return
        }
        attachedHosts[host] = true

        val parent = host.parent as? ViewGroup ?: run {
            log("host has no ViewGroup parent, skip")
            attachedHosts[host] = false   // 下次再试
            return
        }

        val context = host.context

        // 0. 控制中心那套不要接管。
        //
        // 它的宿主（StatBatteryMeterView）爹是 `quick_qs_status_icons`，实测只有 42px 宽，
        // 卡片 147px，怎么挂都会被裁（往上挪又会超出屏幕右边）。
        // 控制中心头部空间本来就紧张，维持系统原样最稳。
        //
        // 判定用资源 id（不看 width）：ensureAttached 发生在布局之前，那时 width 还是 0，
        // 靠宽度判定会漏。
        val qsIconsId = parent.resources.getIdentifier(
            "quick_qs_status_icons", "id", parent.context.packageName)
        if (qsIconsId != 0 && parent.id == qsIconsId) {
            log("skip control-center host (quick_qs_status_icons)")
            // 之前可能已经接管过它（把 host 设成了 INVISIBLE + width=0），
            // 現在不接管了，得把原电池恢复回来，不然控制中心就什么都不显。
            restoreOriginal(host)
            attachedHosts[host] = false   // 保持未接管，下次进来再走这个判断
            return
        }

        val custom = BracketBatteryView(context)
        // 新卡片建好就把当前配置塞进去（否则会闪一下默认尺寸）
        val cfg = currentStyle(context)
        custom.styleConfig = cfg
        android.util.Log.i("BatteryFusion",
            "ensureAttached NEW card host@${System.identityHashCode(host)} " +
                "pillW=${cfg.pillWidth} pillH=${cfg.pillHeight} num=${cfg.batteryNumberSize} " +
                "parent=${parent.javaClass.simpleName}")
        // 发现配置与全局不同 → 以新读的为准，并推给所有卡片（两边保持一致）
        if (cfg != styleConfig) {
            android.util.Log.i("BatteryFusion", "ensureAttached: cfg != styleConfig, resync all")
            applyStyle(cfg)
        }
        viewByHost[host] = custom
        allCustomViews.add(custom)
        knownHosts.add(host)

        // 1. 让原电池视图彻底不参与布局与绘制。
        //    StatBatteryMeterView 自己重写了 dispatchDraw 画电池，
        //    单纯设子视图 INVISIBLE / setWillNotDraw 都拦不住，所以整块 GONE，
        //    占位交给自定义视图。
        hideOriginal(host)

        // 2. 把自定义视图追加到 host 的父容器里
        parent.addView(custom)
        // 新卡片也要应用胶囊左右偏移
        applyPillMargin(custom, custom.styleConfig)

        // 2b. 隐藏状态栏里原生的网速 / Wi-Fi / 信号 / 无SIM卡文本，
        //     内容已全部由新卡片呈现，避免一屏两套。
        hideNativeStatusIcons(host)

        // 3. 首帧就填上数据，避免空白
        refresh(host, custom)

        // 4. 启动网速/信号订阅（跨实例共享，只跑一份）
        startObservers(context)

        // 5. 系统可能在布局完成后又恢复原电池的可见性，多压几次
        handler.post { rehide(host) }
        handler.postDelayed({ rehide(host) }, 500)
        handler.postDelayed({ rehide(host) }, 2000)
        // 6. 锁屏/亮屏重建后可能很晚才把原电池改回来，持续盯一阵
        scheduleRehideWatch(host)
        // 7. 最可靠：自定义视图每次重绘前检查一次 host 是否被改回可见
        watchWithDrawCallback(host)
    }

    /**
     * 隐藏状态栏里原生的那几个图标。
     *
     * 数据已经全部在新卡片里（网络制式 / 信号 / 电量 / 网速），
     * 原生的网速、Wi-Fi、信号、无SIM卡提示再留一份会重复。
     * 它们都在同一个 system_icons 子树 / 状态栏容器里，从 host 往上找根再全树搜 id。
     */
    private fun hideNativeStatusIcons(host: View) {
        // 把全部三套树都扫一遍（状态栏 / 锁屏 / 控制中心）。
        val roots = collectAllIconRoots(host)
        if (roots.isEmpty()) {
            log("hideNativeStatusIcons: no icon root found")
            return
        }
        // 日志只在「真正变化」时打：roots 顺序会随遍历时机变化（walk root 有多个），
        // 直接比 List 会每秒都算「变了」→ 日志爆炸。这里比排序后的类名。
        val rootsSig = roots.map { it.javaClass.name }.sorted()
        if (lastWalkRoots != rootsSig) {
            lastWalkRoots = rootsSig
            log("walkRoots=" + roots.joinToString { it.javaClass.simpleName })
        }
        val res = host.resources
        val pkg = host.context.packageName // 应= com.android.systemui
        val ids = nativeIdsCache(pkg, res) ?: return

        var hit = 0
        fun hide(v: View) {
            nativeHiddenTargets.add(v)
            if (v.visibility != View.GONE) v.visibility = View.GONE
            // 光 GONE 还不够：StatusIconContainer 测量时仍会把子孩子算进去，
            // 导致容器宽 145（可见孩子只有 87）。把 layoutParams.width 也压成 0。
            val lp = v.layoutParams
            if (lp != null && lp.width != 0) {
                lp.width = 0
                v.requestLayout()
            }
        }

        /**
         * 判断一个 View 是不是「状态栏图标槽位」。
         *
         * ColorOS 17 的 statusIcons 里塞了一堆占位 slot（比如 bluetooth 那个
         * StatusBarIconView 宽 34）。这些 slot 只要 visibleState=ICON 就会被
         * StatusIconContainer 算进宽度，但图标又画在我们的卡片后面，
         * 于是看起来就跟胶囊叠在一起。
         *
         * 注意：不能拿 layoutParams.width > 0 当唯一标准 —— hide() 会把 width 压成 0，
         * 下次扫描时就会认不出来，系统再一刷新就把图标又显示回去（这就是之前反复失效的原因）。
         * 所以不能用 width 判定；直接看 visibleState（系统自己维护的状态）。
         */
        fun isIconSlot(v: View): Boolean {
            val name = v.javaClass.name
            val looksLikeSlot = name.contains("StatusBarIconView") ||
                name.contains("SingleBindableStatusBarIcon") ||
                name.contains("ModernStatusBar") ||
                name.contains("StatusBarIcon") ||
                // ColorOS 17 的无 SIM 卡提示 / 信号图标用这个类（无 id，宽度 42）。
                // 它没有 visibleState 字段，所以只能靠可见性判。
                name.contains("StatIconView")
            if (!looksLikeSlot) return false

            // StatIconView 没有 visibleState；它大多数是 GONE 占位（w0/h0）。
            // 只隐藏真的在显示的（已 hide 过的会变成 GONE，下次自然跳过）。
            if (name.contains("StatIconView")) {
                return v.visibility == View.VISIBLE && v.width > 0
            }

            // 找不到 visibleState 字段（不同 ColorOS 版本字段名/声明位置可能不同）时，
            // 宁可当成槽位也要隐藏 —— 反正这个子树里只有状态栏图标。
            val state = runCatching {
                var c: Class<*>? = v.javaClass
                var value: Any? = null
                while (c != null && value == null) {
                    val f = c.declaredFields.firstOrNull { it.name.contains("visibleState") }
                    if (f != null) {
                        f.isAccessible = true
                        value = f.get(v)
                    }
                    c = c.superclass
                }
                value?.toString().orEmpty()
            }.getOrDefault("")
            if (state == "HIDDEN") return false
            return true
        }

        /**
         * 这个图标槽位要不要隐藏。
         *
         * 只隐藏「我们已经在胶囊里代画的」四类：网速 / Wi-Fi / 信号 / 无 SIM 卡。
         * 蓝牙、闹钟、静音、VPN、定位、相机…这些胶囊里没画，必须保留。
         */
        fun shouldHideIcon(v: View): Boolean {
            val name = v.javaClass.name
            // 1) 类名能直接确定「胶囊已代画」的：网速 / Wi-Fi / 信号
            if (name.contains("NetworkSpeed", ignoreCase = true)) return true
            if (name.contains("ModernStatusBarWifi", ignoreCase = true)) return true
            if (name.contains("SingleBindableStatusBarIcon", ignoreCase = true)) return true

            // 2) 其余槽位（StatIconView / StatusBarIconView …）是通用容器：
            //    里面可能是蓝牙 / 闹钟 / 静音 / 无SIM / 信号…
            //    看 contentDescription 文本区分。
            val desc = (v.contentDescription ?: "").toString()
            // 「无SIM卡」「无服务」「仅限紧急呼叫」之类 → 隐藏
            if (isNoSimText(desc)) return true
            // 信号图标（带信号描述） → 隐藏
            if (desc.contains("信号") || desc.contains("signal", ignoreCase = true)) return true

            // 其余一律保留（蓝牙 / 闹钟 / 静音 / VPN / 定位 ...）
            return false
        }

        fun walk(v: View) {
            // 系统网速视图：登记下来，网速文案直接读它（系统自己算的数字）。
            // 注意在 hide() 之前登记，且只登记不修改，避免打断系统的刷新。
            if (v.id == speedViewId || SystemNetworkSpeed.isSpeedView(v)) {
                SystemNetworkSpeed.register(v)
            }
            val id = v.id
            if (id != 0 && ids.contains(id)) {
                hit++
                hide(v)
            } else if (cachedCarrierId != null && id == cachedCarrierId) {
                // 无SIM卡/运营商文本：只有内容为「无…」之类才隐藏，
                // 免得把正常运营商名也藏了
                val t = (v as? android.widget.TextView)?.text?.toString().orEmpty()
                if (isNoSimText(t)) {
                    hit++
                    hide(v)
                }
            } else if (isIconSlot(v)) {
                // 其余状态栏图标槽位：只隐藏我们已经在胶囊里代画的（网速/信号/Wi-Fi/无SIM）。
                // 蓝牙、闹钟、静音…这些我们没画，必须保留，否则会一并被撓。
                if (shouldHideIcon(v)) {
                    hit++
                    hide(v)
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        for (r in roots) walk(r)

        // 注意：不能 removeView。
        // 系统（StatusBarIconControllerImpl）还持着这些 View 的引用并继续写图标，
        // 移除后会在 setNetWorkSpeedIcon 里崩掉，导致 LSPosed 把模块拉进安全模式。
    }

    /** roots 的「签名」（排序后的类名），只用来判断要不要打日志，避开顺序抖动。 */
    private var lastWalkRoots: List<String>? = null

    /**
     * 把全部“可能带原生状态栏图标的根”都列出来。
     *
     * 实测（ColorOS 17）同时存在三套互不相干的 statusIcons：
     *   1) StatusBarWindowView      ← 桌面/下拉顶部
     *   2) NotificationShade 里的 KeyguardStatusBarView ← 锁屏
     *   3) NotificationShade 里的 OplusQuickStatusBarHeader ← 控制中心
     * 只扫一个永远不够：锁屏 host 自己那棵树里已经有 statusIcons，
     * 之前就会“优先返回它”，结果状态栏那套被跳过（bluetooth 槽位又冒出来）。
     */
    private fun collectAllIconRoots(host: View): List<View> {
        val roots = ArrayList<View>(4)

        fun addTreeIfHasIcons(tree: View?) {
            if (tree == null) return
            if (roots.any { it === tree }) return
            if (containsStatusIcons(tree)) roots.add(tree)
        }

        // 1) host 自己所在的窗口
        val ownWindow = runCatching {
            var cur: View = host
            var g = 0
            while (g++ < 20) {
                val p = cur.parent as? View ?: break
                cur = p
            }
            cur
        }.getOrNull()
        addTreeIfHasIcons(ownWindow)

        // 2) 全部窗口根（不限类名）。
        //
        // 实测：状态栏那套 statusIcons 挂在一个 "for_fake" 容器里，
        // 只按 StatusBarWindowView / NotificationShadeWindowView 两个类名筛会漏。
        // 干脆把 mViews 里的每个窗口根都扫一遍，谁里面有 statusIcons 就收下。
        runCatching {
            val wmg = Class.forName("android.view.WindowManagerGlobal")
            val inst = wmg.getMethod("getInstance").invoke(null)
            val f = wmg.getDeclaredField("mViews").apply { isAccessible = true }
            val views = f.get(inst) as? List<*> ?: return@runCatching
            for (o in views) {
                val v = o as? View ?: continue
                addTreeIfHasIcons(v)
            }
        }

        // 3) 实在不行就退回 host 那棵
        if (roots.isEmpty() && ownWindow != null) roots.add(ownWindow)
        return roots
    }
    /** 看一棵视图树里是不是真的有 statusIcons 容器（用来分辨真假/新旧实例）。 */
    private fun containsStatusIcons(root: View): Boolean {
        // 上限放宽到 50000：状态栏窗口的 Compose 互操作子树很容易超过 4000 个节点，
        // 之前 4000 的上限会让它提前退出 → 判成 false → 整棵树被跳过。
        var found = false
        var guard = 0
        val res = root.resources
        val pkg = root.context.packageName
        val target = res.getIdentifier("statusIcons", "id", pkg)
        if (target == 0) return false
        fun go(v: View) {
            if (found || guard++ > 50000) return
            if (v.id == target) {
                found = true
                return
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    go(v.getChildAt(i))
                    if (found) return
                }
            }
        }
        go(root)
        return found
    }

    /** 被隐藏的原生图标，系统若改回可见就再压一次。 */
    private val nativeHiddenTargets =
        java.util.Collections.newSetFromMap(java.util.WeakHashMap<View, Boolean>())

    /**
     * 是不是已被我们强制隐藏的 view。
     *
     * BatteryFusionModule hook 了 View.setVisibility，用来吞掉系统反复写回的 VISIBLE
     * （网速每秒一次）。这里只认同一个 WeakHashMap 里的对象。
     */
    fun isForcedGone(v: View): Boolean = nativeHiddenTargets.contains(v)

    /** 资源 id 只查一次，避免每次巡检都 getIdentifier（较慢）。 */
    private var cachedIds: List<Int>? = null
    private var cachedCarrierId: Int? = null
    private var cachedPkg: String? = null
    /** 系统网速视图的资源 id（network_speed），用于登记给 [SystemNetworkSpeed]。 */
    private var speedViewId: Int = 0

    private fun nativeIdsCache(pkg: String, res: android.content.res.Resources): List<Int>? {
        if (cachedPkg != pkg) {
            cachedPkg = pkg
            speedViewId = runCatching { res.getIdentifier("network_speed", "id", pkg) }
                .getOrDefault(0)
            cachedIds = listOf(
                "network_speed",  // 网速
                "wifi_combo",     // Wi-Fi
                "mobile_group",   // 信号组
                "mobile_combo",   // 信号（ColorOS 17 实际用的那个）
                "mobile_signal",
            )
                .map { res.getIdentifier(it, "id", pkg) }
                .filter { it != 0 }
            cachedCarrierId = res.getIdentifier("carrier_text", "id", pkg).takeIf { it != 0 }
        }
        return cachedIds
    }

    private fun rehideNativeIcons() {
        var bumped = 0
        for (v in nativeHiddenTargets.toList()) {
            if (v.visibility != View.GONE) {
                v.visibility = View.GONE
                bumped++
            }
            val lp = v.layoutParams
            if (lp != null && lp.width != 0) {
                lp.width = 0
                v.requestLayout()
                bumped++
            }
        }
        if (bumped > 0) log("rehideNativeIcons bumped=$bumped total=${nativeHiddenTargets.size}")
    }

    private fun isNoSimText(t: String): Boolean =
        t.contains("无SIM") || t.contains("无 SIM") || t.contains("无服务") ||
            t.contains("仅限紧急呼叫") ||
            t.contains("No SIM", ignoreCase = true) ||
            t.contains("Emergency", ignoreCase = true)

    /**
     * 把 rehide 挂到视图树的重绘回调上。
     * 比定时器灵感：只要屏幕在刷新就会检查，息屏/亮屏/锁屏切换都躲不掉。
     */
    private fun watchWithDrawCallback(host: View) {
        // ViewTreeObserver 是整棵视图树共享的，
        // 挂 host 上比仅挂自定义视图更早/更可靠（系统改完 visibility 马上就被压回去）。
        val vto = host.viewTreeObserver
        val listener = android.view.ViewTreeObserver.OnDrawListener {
            rehide(host)
            rehideNativeIcons()
        }
        vto.addOnDrawListener(listener)
        host.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                runCatching { vto.removeOnDrawListener(listener) }
                v.removeOnAttachStateChangeListener(this)
            }
        })
    }

    fun onDarkChanged(host: View, intensity: Float) {
        viewByHost[host]?.darkIntensity = intensity
        // 亮屏/锁屏切换时系统会走 onDarkChanged，顺便把原电池再压一次
        rehide(host)
    }

    /** super.onAttachedToWindow() 之后系统可能又把 visibility 改回去，再压一次。 */
    fun rehide(host: View) {
        if (viewByHost[host] == null) return
        if (host.visibility != View.INVISIBLE || host.layoutParams?.width != 0) {
            hideOriginal(host)
        }
        // 锁屏树重建后原生图标会重新出现，所以巡检时重新遍历一次
        hideNativeStatusIcons(host)
    }

    // ------------------------------------------------------------------ 内部

    /**
     * 让 StatBatteryMeterView 不参与绘制，但保留布局占位。
     *
     * 之前用的是 GONE + width=0，结果是父容器被算成 0 高（end side 只有 78 高），
     * 我们的卡片就跟着被裁成了 52，胶囊下沿和网速文字都没了。
     *
     * 改成 INVISIBLE：
     *  - 不绘制（dispatchDraw 不会跑，原生电池不见了）
     *  - 仍然测量/占位，父容器高度正常，卡片能完整画出来
     *  - 宽度压成 0 但不 GONE，避免占掉状态栏右侧 34px，又不会改变容器高度
     *
     * 不 remove() 是为了避免系统后续写它时拿到空引用。
     */
    private fun hideOriginal(host: View) {
        host.visibility = View.INVISIBLE
        val lp = host.layoutParams
        if (lp != null && lp.width != 0) {
            lp.width = 0
            host.requestLayout()
        }
    }

    /**
     * 把之前 hideOriginal() 压下去的原电池恢复成系统原样。
     *
     * 用在“不再接管这个 host”的时候（比如控制中心那套）。
     * 不恢复的话，控制中心头部就一个电池图标都没了。
     */
    private fun restoreOriginal(host: View) {
        if (host.visibility != View.VISIBLE) host.visibility = View.VISIBLE
        val lp = host.layoutParams
        if (lp != null && lp.width == 0) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            host.requestLayout()
        }
    }

    private fun refresh(host: View, custom: BracketBatteryView) {
        // 锁屏/桌面是两套卡片，可能有一张是在配置未就绪时建的（拿到 DEFAULT）。
        // 每次 refresh（bindViewModel 都会走）时把全局配置补上去，保证两边一致。
        if (custom.styleConfig != styleConfig) {
            android.util.Log.i("BatteryFusion",
                "refresh: resync styleConfig on host@${System.identityHashCode(host)} " +
                    "pillW=${styleConfig.pillWidth} -> ${styleConfig.pillWidth}")
            custom.styleConfig = styleConfig
            applyPillMargin(custom, styleConfig)
        }

        custom.batteryLevel = BatteryDataSource.batteryLevel(host)
        custom.charging = BatteryDataSource.isCharging(host)
        custom.chargeColor = BatteryDataSource.chargeIconColor(host)
        log("refresh level=${custom.batteryLevel} charging=${custom.charging} " +
            "chargeColor=0x${Integer.toHexString(custom.chargeColor)}")
    }

    private fun startObservers(context: Context) {
        if (!speedTaskStarted.compareAndSet(false, true)) return
        appContext = context.applicationContext ?: context

        val ctx = appContext ?: context

        // --- 先载入尺寸配置，并监听后续变更（设置界面改完立即生效） ---
        applyStyle(currentStyle(ctx))
        registerStyleObserver(ctx)

        // --- 网速 + 网络制式 + 双卡信号：统一推给所有活着的卡片 ---
        speedExecutor.scheduleAtFixedRate({
            val type = NetworkState.currentType(ctx)
            val sim = SimState.current(ctx)
            // 是否联网（Wi-Fi 已连接 / 移动数据已开）：不联网就不显示底部网速
            val online = NetworkState.isOnline(ctx)
            // 自己采样的网速在后台线程算（TrafficStats 两帧相减），只当系统值读不到时的兜底
            val fallbackText = NetworkSpeed.sample()
            val nowSec = System.currentTimeMillis() / 1000
            handler.post {
                // 网速优先用系统自己算好的文本（系统网速视图里显示的）——
                // 主线程读，和系统同一秒刷新，数字/单位规则完全一致。
                val sysText = SystemNetworkSpeed.current()
                // 系统给 0（飞行模式 / 刚连上 / 切网）时 current() 会返回 null，
                // 这时才走自己扣掉 lo 的兜底采样；两个都是空就沿用上一次的显示，
                // 避免下载过程中冒一下死 0.00。
                val candidate = sysText ?: fallbackText
                val text = if (sysText == null && isZeroSpeed(candidate)) {
                    lastSpeedText
                } else {
                    candidate
                }
                if (text.isNotEmpty()) lastSpeedText = text
                if (sysText == null) {
                    // 读不到系统值就要靠兜底了，日志最多每 10 秒打一次，避免刷屏
                    if (nowSec - lastSysSpeedMissLog >= 10) {
                        lastSysSpeedMissLog = nowSec
                        log("system speed unavailable, fallback: $candidate (${SystemNetworkSpeed.describe()})")
                    }
                }
                for (v in allCustomViews.toList()) {
                    v.networkSpeedText = text
                    if (v.online != online) v.online = online
                    if (v.networkType != type) v.networkType = type
                    if (v.hasLeftSim != sim.hasLeftSim) v.hasLeftSim = sim.hasLeftSim
                    if (v.hasRightSim != sim.hasRightSim) v.hasRightSim = sim.hasRightSim
                    if (v.leftSignal != sim.leftSignal) v.leftSignal = sim.leftSignal
                    if (v.rightSignal != sim.rightSignal) v.rightSignal = sim.rightSignal
                }
            }
        }, 0, 1, java.util.concurrent.TimeUnit.SECONDS)

        // --- 电量 / 充电：广播推到所有卡片，并顺手把新建的卡片拉齐 ---
        registerBatteryReceiver(ctx) { level, charging ->
            handler.post {
                for (v in allCustomViews.toList()) {
                    v.batteryLevel = level
                    v.charging = charging
                }
                // 锁屏/亮屏后新建的 host 可能还没 refresh 过；
                // 同时也把系统的 chargeIconColor（快充蓝/VOOC 绿/普通白）刷进来。
                for ((host, view) in viewByHost.entries.toList()) {
                    refresh(host, view)
                    rehide(host)
                }
            }
        }

        // --- 周期重新扫描原生图标 ---
        // 实测：bluetooth 等 slot 会在首轮 walk 之后才被系统创建/加入（isCollecting 变化时才加）。
        // 只靠重绘回调（OnDrawListener）不会再走 walk，所以新 slot 永远漏掉。
        // 这里每秒重新 walk 一次，把后来才出现的 slot 也压下去。
        handler.postDelayed(object : Runnable {
            override fun run() {
                for (h in knownHosts.toList()) {
                    runCatching { hideNativeStatusIcons(h) }
                }
                runCatching { rehideNativeIcons() }
                handler.postDelayed(this, 1000)
            }
        }, 1000)
    }

    /**
     * 持续盯一段时间：系统在锁屏/亮屏重建时可能反复把原电池的 visibility 改回去。
     */
    private fun scheduleRehideWatch(host: View) {
        var left = 10
        val task = object : Runnable {
            override fun run() {
                if (left-- <= 0) return
                if (viewByHost[host] == null) return
                rehide(host)
                handler.postDelayed(this, 1500)
            }
        }
        handler.postDelayed(task, 3000)
    }

    /**
     * 监听设置界面对尺寸的修改。
     *
     * ContentProvider 的 notifyChange 在跨进程时可能被 ColorOS 拦，
     * 所以再加一个「每秒比对文件 mtime」的定时器兜底，保证即时生效。
     */
    private fun registerStyleObserver(context: Context) {
        val resolver = context.contentResolver
        val observer = object : android.database.ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                val cfg = currentStyle(context)
                if (cfg != styleConfig) applyStyle(cfg)
            }
        }
        runCatching {
            resolver.registerContentObserver(StyleConfigProvider.CONTENT_URI, true, observer)
        }.onFailure { log("registerStyleObserver failed: $it") }

        // 文件 mtime 兜底轮询
        var lastStamp = styleFileStamp()
        handler.postDelayed(object : Runnable {
            override fun run() {
                val stamp = styleFileStamp()
                if (stamp != lastStamp) {
                    lastStamp = stamp
                    val cfg = currentStyle(context)
                    if (cfg != styleConfig) applyStyle(cfg)
                }
                handler.postDelayed(this, 1000)
            }
        }, 1000)
    }

    /** 配置文件最后修改时间，用于轮询比对。读不到返回 -1。 */
    private fun styleFileStamp(): Long {
        return runCatching {
            val f = java.io.File("/data/local/tmp/fkstubs_battery_style.properties")
            if (f.exists()) f.lastModified() else -1L
        }.getOrDefault(-1L)
    }

    private fun registerBatteryReceiver(
        context: Context,
        onUpdate: (level: Int, charging: Boolean) -> Unit,
    ) {
        val filter = android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
        context.registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: android.content.Intent?) {
                if (intent == null) return
                val level = intent.getIntExtra("level", 0)
                val max = intent.getIntExtra("scale", 100)
                val pct = if (max > 0) level * 100 / max else level
                val charged = intent.getIntExtra("plugged", 0) != 0
                onUpdate(pct, charged)
            }
        }, filter)
    }

    private fun log(msg: String) {
        // 优先走 libxposed 的 logger（能进 modules 日志），否则退回 Logcat
        val logger = Diag.logger
        if (logger != null) runCatching { logger.invoke(msg) }
        runCatching { android.util.Log.d(TAG, msg) }
    }
}
