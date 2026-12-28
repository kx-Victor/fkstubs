package io.github.fkstubs.statusbarbattery

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.net.Uri

/**
 * 配置存储的 ContentProvider。
 *
 * 模块（SystemUI 进程）与设置 App 是不同进程，SharedPreferences 无法跨进程通知，
 * 所以真正的读/写都走 ContentProvider + notifyChange，模块侧用 ContentObserver 监听。
 *
 * 实现上仍然把数据落在 SharedPreferences（同进程内读写），
 * 但**读/写都通过 ContentProvider**，这样 notifyChange 才能跨进程传达。
 */
class StyleConfigProvider : ContentProvider() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(): Boolean {
        prefs = requireNotNull(context).getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        // 用一个单行 Cursor 返回所有配置，供跨进程读取
        val c = android.database.MatrixCursor(COLUMNS)
        c.addRow(arrayOf<Any>(
            prefs.getFloat(KEY_NETWORK_TYPE_SIZE, BatteryStyleConfig.DEFAULT_NETWORK_TYPE_SIZE),
            prefs.getFloat(KEY_SPEED_SIZE, BatteryStyleConfig.DEFAULT_SPEED_SIZE),
            prefs.getFloat(KEY_SIGNAL_HEIGHT, BatteryStyleConfig.DEFAULT_SIGNAL_HEIGHT),
            prefs.getFloat(KEY_BATTERY_NUMBER_SIZE, BatteryStyleConfig.DEFAULT_BATTERY_NUMBER_SIZE),
            prefs.getFloat(KEY_PILL_HEIGHT, BatteryStyleConfig.DEFAULT_PILL_HEIGHT),
            prefs.getFloat(KEY_PILL_WIDTH, BatteryStyleConfig.DEFAULT_PILL_WIDTH),
            prefs.getFloat(KEY_NETWORK_OFFSET_X, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_NETWORK_OFFSET_Y, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_PILL_OFFSET_X, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_SPEED_OFFSET_Y, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_PILL_OFFSET_Y, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_SPEED_OFFSET_X, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_NUMBER_OFFSET_X, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_NUMBER_OFFSET_Y, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_SIGNAL_OFFSET_X, BatteryStyleConfig.DEFAULT_OFFSET),
            prefs.getFloat(KEY_SIGNAL_OFFSET_Y, BatteryStyleConfig.DEFAULT_OFFSET),
            // 四个显示开关：用 1f/0f 存（与其他列类型保持一致：全是 float）
            prefs.getFloat(KEY_SHOW_NETWORK_TYPE, if (BatteryStyleConfig.DEFAULT_SHOW) 1f else 0f),
            prefs.getFloat(KEY_SHOW_SIGNAL, if (BatteryStyleConfig.DEFAULT_SHOW) 1f else 0f),
            prefs.getFloat(KEY_SHOW_BATTERY_NUMBER, if (BatteryStyleConfig.DEFAULT_SHOW) 1f else 0f),
            prefs.getFloat(KEY_SHOW_SPEED, if (BatteryStyleConfig.DEFAULT_SHOW) 1f else 0f),
        ))
        return c
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        if (values != null) {
            prefs.edit().apply {
                values.getAsFloat(KEY_NETWORK_TYPE_SIZE)?.let { putFloat(KEY_NETWORK_TYPE_SIZE, it) }
                values.getAsFloat(KEY_SPEED_SIZE)?.let { putFloat(KEY_SPEED_SIZE, it) }
                values.getAsFloat(KEY_SIGNAL_HEIGHT)?.let { putFloat(KEY_SIGNAL_HEIGHT, it) }
                values.getAsFloat(KEY_BATTERY_NUMBER_SIZE)?.let { putFloat(KEY_BATTERY_NUMBER_SIZE, it) }
                values.getAsFloat(KEY_PILL_HEIGHT)?.let { putFloat(KEY_PILL_HEIGHT, it) }
                values.getAsFloat(KEY_PILL_WIDTH)?.let { putFloat(KEY_PILL_WIDTH, it) }
                values.getAsFloat(KEY_NETWORK_OFFSET_X)?.let { putFloat(KEY_NETWORK_OFFSET_X, it) }
                values.getAsFloat(KEY_NETWORK_OFFSET_Y)?.let { putFloat(KEY_NETWORK_OFFSET_Y, it) }
                values.getAsFloat(KEY_PILL_OFFSET_X)?.let { putFloat(KEY_PILL_OFFSET_X, it) }
                values.getAsFloat(KEY_SPEED_OFFSET_Y)?.let { putFloat(KEY_SPEED_OFFSET_Y, it) }
                values.getAsFloat(KEY_PILL_OFFSET_Y)?.let { putFloat(KEY_PILL_OFFSET_Y, it) }
                values.getAsFloat(KEY_SPEED_OFFSET_X)?.let { putFloat(KEY_SPEED_OFFSET_X, it) }
                values.getAsFloat(KEY_NUMBER_OFFSET_X)?.let { putFloat(KEY_NUMBER_OFFSET_X, it) }
                values.getAsFloat(KEY_NUMBER_OFFSET_Y)?.let { putFloat(KEY_NUMBER_OFFSET_Y, it) }
                values.getAsFloat(KEY_SIGNAL_OFFSET_X)?.let { putFloat(KEY_SIGNAL_OFFSET_X, it) }
                values.getAsFloat(KEY_SIGNAL_OFFSET_Y)?.let { putFloat(KEY_SIGNAL_OFFSET_Y, it) }
                values.getAsFloat(KEY_SHOW_NETWORK_TYPE)?.let { putFloat(KEY_SHOW_NETWORK_TYPE, it) }
                values.getAsFloat(KEY_SHOW_SIGNAL)?.let { putFloat(KEY_SHOW_SIGNAL, it) }
                values.getAsFloat(KEY_SHOW_BATTERY_NUMBER)?.let { putFloat(KEY_SHOW_BATTERY_NUMBER, it) }
                values.getAsFloat(KEY_SHOW_SPEED)?.let { putFloat(KEY_SHOW_SPEED, it) }
            }.commit()
            requireNotNull(context).contentResolver.notifyChange(uri, null, true)
        }
        return uri
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        insert(uri, values)?.let { 1 } ?: 0

    companion object {
        const val AUTHORITY = "io.github.fkstubs.statusbarbattery.style"
        const val PREF = "battery_style"

        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/style")

        const val COL_NETWORK_TYPE_SIZE = "network_type_size"
        const val COL_SPEED_SIZE = "speed_size"
        const val COL_SIGNAL_HEIGHT = "signal_height"
        const val COL_BATTERY_NUMBER_SIZE = "battery_number_size"
        const val COL_PILL_HEIGHT = "pill_height"
        const val COL_PILL_WIDTH = "pill_width"
        const val COL_NETWORK_OFFSET_X = "network_offset_x"
        const val COL_NETWORK_OFFSET_Y = "network_offset_y"
        const val COL_PILL_OFFSET_X = "pill_offset_x"
        const val COL_SPEED_OFFSET_Y = "speed_offset_y"
        const val COL_PILL_OFFSET_Y = "pill_offset_y"
        const val COL_SPEED_OFFSET_X = "speed_offset_x"
        const val COL_NUMBER_OFFSET_X = "number_offset_x"
        const val COL_NUMBER_OFFSET_Y = "number_offset_y"
        const val COL_SIGNAL_OFFSET_X = "signal_offset_x"
        const val COL_SIGNAL_OFFSET_Y = "signal_offset_y"
        const val COL_SHOW_NETWORK_TYPE = "show_network_type"
        const val COL_SHOW_SIGNAL = "show_signal"
        const val COL_SHOW_BATTERY_NUMBER = "show_battery_number"
        const val COL_SHOW_SPEED = "show_speed"

        private val COLUMNS = arrayOf(
            COL_NETWORK_TYPE_SIZE,
            COL_SPEED_SIZE,
            COL_SIGNAL_HEIGHT,
            COL_BATTERY_NUMBER_SIZE,
            COL_PILL_HEIGHT,
            COL_PILL_WIDTH,
            COL_NETWORK_OFFSET_X,
            COL_NETWORK_OFFSET_Y,
            COL_PILL_OFFSET_X,
            COL_SPEED_OFFSET_Y,
            COL_PILL_OFFSET_Y,
            COL_SPEED_OFFSET_X,
            COL_NUMBER_OFFSET_X,
            COL_NUMBER_OFFSET_Y,
            COL_SIGNAL_OFFSET_X,
            COL_SIGNAL_OFFSET_Y,
            COL_SHOW_NETWORK_TYPE,
            COL_SHOW_SIGNAL,
            COL_SHOW_BATTERY_NUMBER,
            COL_SHOW_SPEED,
        )

        // 供 SettingsActivity 引用（与 ContentValues 的列名一致）
        val KEY_NETWORK_TYPE_SIZE = COL_NETWORK_TYPE_SIZE
        val KEY_SPEED_SIZE = COL_SPEED_SIZE
        val KEY_SIGNAL_HEIGHT = COL_SIGNAL_HEIGHT
        val KEY_BATTERY_NUMBER_SIZE = COL_BATTERY_NUMBER_SIZE
        val KEY_PILL_HEIGHT = COL_PILL_HEIGHT
        val KEY_PILL_WIDTH = COL_PILL_WIDTH
        val KEY_NETWORK_OFFSET_X = COL_NETWORK_OFFSET_X
        val KEY_NETWORK_OFFSET_Y = COL_NETWORK_OFFSET_Y
        val KEY_PILL_OFFSET_X = COL_PILL_OFFSET_X
        val KEY_SPEED_OFFSET_Y = COL_SPEED_OFFSET_Y
        val KEY_PILL_OFFSET_Y = COL_PILL_OFFSET_Y
        val KEY_SPEED_OFFSET_X = COL_SPEED_OFFSET_X
        val KEY_NUMBER_OFFSET_X = COL_NUMBER_OFFSET_X
        val KEY_NUMBER_OFFSET_Y = COL_NUMBER_OFFSET_Y
        val KEY_SIGNAL_OFFSET_X = COL_SIGNAL_OFFSET_X
        val KEY_SIGNAL_OFFSET_Y = COL_SIGNAL_OFFSET_Y
        val KEY_SHOW_NETWORK_TYPE = COL_SHOW_NETWORK_TYPE
        val KEY_SHOW_SIGNAL = COL_SHOW_SIGNAL
        val KEY_SHOW_BATTERY_NUMBER = COL_SHOW_BATTERY_NUMBER
        val KEY_SHOW_SPEED = COL_SHOW_SPEED

        private fun diag(msg: String) {
            Diag.logger?.invoke(msg)
            runCatching { android.util.Log.d("BatteryFusion", msg) }
        }

        /**
         * 读配置。
         *
         * 只用 ContentProvider 一个通道。
         *
         * 之前还有「文件兜底」，但双层通道有个坑：
         * App 写文件需要 root（实际拿不到，写入失败），文件里会留着陈旧值；
         * 一旦某次 provider 读失败退回文件，就会拿到旧值，
         * 导致锁屏与桌面一个读 provider、一个读文件，胶囊大小不一致。
         * 现在只信 provider，读不到就用 DEFAULT——至少两边一致。
         */
        fun load(context: Context): BatteryStyleConfig {
            val fromProvider = loadFromProvider(context)
            val cfg = fromProvider ?: BatteryStyleConfig.DEFAULT
            diag("StyleConfig.load ok=${fromProvider != null} " +
                "pillW=${cfg.pillWidth} pillH=${cfg.pillHeight} num=${cfg.batteryNumberSize}")
            return cfg
        }

        private fun loadFromProvider(context: Context): BatteryStyleConfig? {
            val cursor = runCatching {
                context.contentResolver.query(CONTENT_URI, COLUMNS, null, null, null)
            }.getOrNull() ?: return null

            return cursor.use {
                if (!it.moveToFirst()) return@use null
                runCatching {
                    BatteryStyleConfig(
                        networkTypeSize = it.getFloat(it.getColumnIndexOrThrow(COL_NETWORK_TYPE_SIZE)),
                        speedSize = it.getFloat(it.getColumnIndexOrThrow(COL_SPEED_SIZE)),
                        signalHeight = it.getFloat(it.getColumnIndexOrThrow(COL_SIGNAL_HEIGHT)),
                        batteryNumberSize = it.getFloat(it.getColumnIndexOrThrow(COL_BATTERY_NUMBER_SIZE)),
                        pillHeight = it.getFloat(it.getColumnIndexOrThrow(COL_PILL_HEIGHT)),
                        pillWidth = it.getFloat(it.getColumnIndexOrThrow(COL_PILL_WIDTH)),
                        networkOffsetX = it.getFloat(it.getColumnIndexOrThrow(COL_NETWORK_OFFSET_X)),
                        networkOffsetY = it.getFloat(it.getColumnIndexOrThrow(COL_NETWORK_OFFSET_Y)),
                        pillOffsetX = it.getFloat(it.getColumnIndexOrThrow(COL_PILL_OFFSET_X)),
                        speedOffsetY = it.getFloat(it.getColumnIndexOrThrow(COL_SPEED_OFFSET_Y)),
                        pillOffsetY = it.getFloat(it.getColumnIndexOrThrow(COL_PILL_OFFSET_Y)),
                        speedOffsetX = it.getFloat(it.getColumnIndexOrThrow(COL_SPEED_OFFSET_X)),
                        numberOffsetX = it.getFloat(it.getColumnIndexOrThrow(COL_NUMBER_OFFSET_X)),
                        numberOffsetY = it.getFloat(it.getColumnIndexOrThrow(COL_NUMBER_OFFSET_Y)),
                        signalOffsetX = it.getFloat(it.getColumnIndexOrThrow(COL_SIGNAL_OFFSET_X)),
                        signalOffsetY = it.getFloat(it.getColumnIndexOrThrow(COL_SIGNAL_OFFSET_Y)),
                        showNetworkType = it.getFloat(it.getColumnIndexOrThrow(COL_SHOW_NETWORK_TYPE)) > 0.5f,
                        showSignal = it.getFloat(it.getColumnIndexOrThrow(COL_SHOW_SIGNAL)) > 0.5f,
                        showBatteryNumber = it.getFloat(it.getColumnIndexOrThrow(COL_SHOW_BATTERY_NUMBER)) > 0.5f,
                        showSpeed = it.getFloat(it.getColumnIndexOrThrow(COL_SHOW_SPEED)) > 0.5f,
                    ).clamped()
                }.getOrNull()
            }
        }

        /**
         * 写配置：双写
         *  1) ContentProvider（App 写自己进程的 provider，直接生效；后续 notifyChange 通知模块）
         *  2) 文件（兜底，万一 provider 被拦）
         */
        fun save(context: Context, config: BatteryStyleConfig) {
            val c = config.clamped()
            val values = ContentValues().apply {
                put(COL_NETWORK_TYPE_SIZE, c.networkTypeSize)
                put(COL_SPEED_SIZE, c.speedSize)
                put(COL_SIGNAL_HEIGHT, c.signalHeight)
                put(COL_BATTERY_NUMBER_SIZE, c.batteryNumberSize)
                put(COL_PILL_HEIGHT, c.pillHeight)
                put(COL_PILL_WIDTH, c.pillWidth)
                put(COL_NETWORK_OFFSET_X, c.networkOffsetX)
                put(COL_NETWORK_OFFSET_Y, c.networkOffsetY)
                put(COL_PILL_OFFSET_X, c.pillOffsetX)
                put(COL_SPEED_OFFSET_Y, c.speedOffsetY)
                put(COL_PILL_OFFSET_Y, c.pillOffsetY)
                put(COL_SPEED_OFFSET_X, c.speedOffsetX)
                put(COL_NUMBER_OFFSET_X, c.numberOffsetX)
                put(COL_NUMBER_OFFSET_Y, c.numberOffsetY)
                put(COL_SIGNAL_OFFSET_X, c.signalOffsetX)
                put(COL_SIGNAL_OFFSET_Y, c.signalOffsetY)
                put(COL_SHOW_NETWORK_TYPE, if (c.showNetworkType) 1f else 0f)
                put(COL_SHOW_SIGNAL, if (c.showSignal) 1f else 0f)
                put(COL_SHOW_BATTERY_NUMBER, if (c.showBatteryNumber) 1f else 0f)
                put(COL_SHOW_SPEED, if (c.showSpeed) 1f else 0f)
            }
            // 只写 provider。不再双写文件（文件写不进去会留陈旧值，反而造成两边不一致）
            runCatching { context.contentResolver.update(CONTENT_URI, values, null, null) }
            runCatching { context.contentResolver.notifyChange(CONTENT_URI, null) }
        }
    }
}
