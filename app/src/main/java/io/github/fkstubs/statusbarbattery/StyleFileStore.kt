package io.github.fkstubs.statusbarbattery

import android.content.Context
import java.io.File
import java.util.Properties

/**
 * 配置的文件共享存储。
 *
 * 为什么不用 ContentProvider：
 *   SystemUI 进程去 query 我们这个 App 的 provider 时，被 ColorOS 拦了，
 *   返回的 cursor 是 null，读到的永远是默认值（只有 App 自己才能正常读）。
 *
 * 为什么用 /data/local/tmp：
 *   该目录权限 drwxrwx--x，其他 uid 能「穿过去」读已知路径的文件；
 *    只要文件本身 chmod 644，SystemUI 进程就能读。
 *
 * 写入：App 没有 root，所以通过 `su` 执行 shell 命令写文件（KernelSU 会弹授权）。
 * 读取：SystemUI 进程直接 FileInputStream 读，不需要 root。
 */
internal object StyleFileStore {

    private const val FILE_NAME = "fkstubs_battery_style.properties"
    private val FILE_PATH = "/data/local/tmp/$FILE_NAME"

    private const val KEY_NETWORK_TYPE_SIZE = "network_type_size"
    private const val KEY_SPEED_SIZE = "speed_size"
    private const val KEY_SIGNAL_HEIGHT = "signal_height"
    private const val KEY_BATTERY_NUMBER_SIZE = "battery_number_size"
    private const val KEY_PILL_HEIGHT = "pill_height"
    private const val KEY_PILL_WIDTH = "pill_width"
    private const val KEY_NETWORK_OFFSET_X = "network_offset_x"
    private const val KEY_NETWORK_OFFSET_Y = "network_offset_y"
    private const val KEY_PILL_OFFSET_X = "pill_offset_x"
    private const val KEY_SPEED_OFFSET_Y = "speed_offset_y"
    private const val KEY_PILL_OFFSET_Y = "pill_offset_y"
    private const val KEY_SPEED_OFFSET_X = "speed_offset_x"
    private const val KEY_NUMBER_OFFSET_X = "number_offset_x"
    private const val KEY_NUMBER_OFFSET_Y = "number_offset_y"
    private const val KEY_SIGNAL_OFFSET_X = "signal_offset_x"
    private const val KEY_SIGNAL_OFFSET_Y = "signal_offset_y"

    private fun file(): File = File(FILE_PATH)

    /** 读配置。SystemUI 进程（或 App 自己）都能读，不需要 root。 */
    fun load(context: Context): BatteryStyleConfig {
        val f = file()
        if (!f.exists() || !f.canRead()) return BatteryStyleConfig.DEFAULT
        return runCatching {
            val p = Properties()
            f.inputStream().use { p.load(it) }
            BatteryStyleConfig(
                networkTypeSize = p.getProperty(KEY_NETWORK_TYPE_SIZE)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_NETWORK_TYPE_SIZE,
                speedSize = p.getProperty(KEY_SPEED_SIZE)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_SPEED_SIZE,
                signalHeight = p.getProperty(KEY_SIGNAL_HEIGHT)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_SIGNAL_HEIGHT,
                batteryNumberSize = p.getProperty(KEY_BATTERY_NUMBER_SIZE)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_BATTERY_NUMBER_SIZE,
                pillHeight = p.getProperty(KEY_PILL_HEIGHT)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_PILL_HEIGHT,
                pillWidth = p.getProperty(KEY_PILL_WIDTH)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_PILL_WIDTH,
                networkOffsetX = p.getProperty(KEY_NETWORK_OFFSET_X)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                networkOffsetY = p.getProperty(KEY_NETWORK_OFFSET_Y)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                pillOffsetX = p.getProperty(KEY_PILL_OFFSET_X)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                speedOffsetY = p.getProperty(KEY_SPEED_OFFSET_Y)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                pillOffsetY = p.getProperty(KEY_PILL_OFFSET_Y)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                speedOffsetX = p.getProperty(KEY_SPEED_OFFSET_X)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                numberOffsetX = p.getProperty(KEY_NUMBER_OFFSET_X)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                numberOffsetY = p.getProperty(KEY_NUMBER_OFFSET_Y)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                signalOffsetX = p.getProperty(KEY_SIGNAL_OFFSET_X)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
                signalOffsetY = p.getProperty(KEY_SIGNAL_OFFSET_Y)
                    ?.toFloatOrNull() ?: BatteryStyleConfig.DEFAULT_OFFSET,
            ).clamped()
        }.getOrElse { BatteryStyleConfig.DEFAULT }
    }

    /**
     * 写配置。App 没有 root，所以通过 su 执行一段 shell 脚本写文件并 chmod 644。
     * 在 SystemUI 进程里（模块侧）不会调用这里。
     */
    fun save(context: Context, config: BatteryStyleConfig) {
        val c = config.clamped()
        android.util.Log.d("BatteryFusion", "StyleFileStore.save pillWidth=${c.pillWidth}")

        val props = buildString {
            appendLine(KEY_NETWORK_TYPE_SIZE).append('=').appendLine(c.networkTypeSize)
            appendLine(KEY_SPEED_SIZE).append('=').appendLine(c.speedSize)
            appendLine(KEY_SIGNAL_HEIGHT).append('=').appendLine(c.signalHeight)
            appendLine(KEY_BATTERY_NUMBER_SIZE).append('=').appendLine(c.batteryNumberSize)
            appendLine(KEY_PILL_HEIGHT).append('=').appendLine(c.pillHeight)
            appendLine(KEY_PILL_WIDTH).append('=').appendLine(c.pillWidth)
            appendLine(KEY_NETWORK_OFFSET_X).append('=').appendLine(c.networkOffsetX)
            appendLine(KEY_NETWORK_OFFSET_Y).append('=').appendLine(c.networkOffsetY)
            appendLine(KEY_PILL_OFFSET_X).append('=').appendLine(c.pillOffsetX)
            appendLine(KEY_SPEED_OFFSET_Y).append('=').appendLine(c.speedOffsetY)
            appendLine(KEY_PILL_OFFSET_Y).append('=').appendLine(c.pillOffsetY)
            appendLine(KEY_SPEED_OFFSET_X).append('=').appendLine(c.speedOffsetX)
            appendLine(KEY_NUMBER_OFFSET_X).append('=').appendLine(c.numberOffsetX)
            appendLine(KEY_NUMBER_OFFSET_Y).append('=').appendLine(c.numberOffsetY)
            appendLine(KEY_SIGNAL_OFFSET_X).append('=').appendLine(c.signalOffsetX)
            appendLine(KEY_SIGNAL_OFFSET_Y).append('=').appendLine(c.signalOffsetY)
        }

        // 用 base64 传内容，避开 shell 转义问题
        val b64 = android.util.Base64.encodeToString(
            props.toByteArray(), android.util.Base64.NO_WRAP
        )

        val script = "echo $b64 | base64 -d > $FILE_PATH && chmod 644 $FILE_PATH"
        val ok = runCatching { execSu(script) }.getOrDefault(false)

        if (!ok) {
            // 兜底：直接写（如果 App 碰巧有权限的话）
            runCatching {
                file().outputStream().use { it.write(props.toByteArray()) }
                file().setReadable(true, false)
            }
        }
    }

    /** 通过 su 执行 shell 脚本。注意用绝对路径：App 进程的 PATH 里没有 /system/bin。 */
    private fun execSu(script: String): Boolean {
        val candidates = listOf("/system/bin/su", "/system/xbin/su", "/data/adb/ksu/bin/su")
        val found = candidates.filter { java.io.File(it).exists() }
        android.util.Log.d("BatteryFusion", "execSu candidates=$found")
        if (found.isEmpty()) {
            android.util.Log.e("BatteryFusion", "execSu: no su binary found")
            return false
        }
        for (exe in found) {
            try {
                val p = ProcessBuilder(exe, "-c", script)
                    .redirectErrorStream(true)
                    .start()
                val out = p.inputStream.bufferedReader().readText()
                val code = p.waitFor()
                android.util.Log.d("BatteryFusion", "execSu($exe) code=$code out=$out")
                return code == 0
            } catch (t: Throwable) {
                android.util.Log.e("BatteryFusion", "execSu($exe) threw: $t")
            }
        }
        return false
    }
}
