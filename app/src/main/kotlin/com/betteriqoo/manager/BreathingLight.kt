package com.betteriqoo.manager

import android.os.Build

internal enum class BreathMode(val label: String) {
    OFF("关闭"),
    CONSTANT("常亮"),
    BREATHING("呼吸灯"),
    DREAM("七彩梦境"),
}

internal data class BreathConfig(
    val mode: BreathMode = BreathMode.OFF,
    val color: Int = 0xFFFFFF,
    val level: Int = 15,
    val imax: Int = 2,
    val riseMs: Int = 770,
    val holdMs: Int = 1040,
    val fallMs: Int = 768,
    val offMs: Int = 2496,
    val cycle: Int = 0,
)

/**
 * iQOO Z10x（vivo V2445A）呼吸灯控制。
 *
 * 硬件：Awinic AW2027 三通道 RGB 恒流驱动（I2C 0x64，`leds_aw2027` V1.0.2）。
 * 节点：`/sys/class/leds/led_breathe_vivo`（仅 root 可写）。
 * - `led_on_multi "R G B"` / `led_breath_multi "R G B"`：进入常亮 / 呼吸模式并打开通道
 * - `aw_imax`（0..3）：GCR2.IMAX，5 / 10 / 15 / 30 mA
 * - `reg`：`"addr value"`（hex）直接写寄存器；R=0x32、G=0x33、B=0x31
 * - `0x37..0x3f`：三通道呼吸时序，每通道 3 字节：`(rise<<4)|hold`、`(fall<<4)|off`、`cycle`
 */
internal object BreathingLight {
    const val NODE_DIR = "/sys/class/leds/led_breathe_vivo"
    private const val DREAM_PID_FILE = "/data/local/tmp/betteriqoo_breath_dream.pid"
    private const val DREAM_COLOR_DELAY = "0.35"
    private val DREAM_COLORS = listOf(
        0xFF0000, // red
        0xFF8000, // orange
        0xFFFF00, // yellow
        0x00FF00, // green
        0x00FFFF, // cyan
        0x0000FF, // blue
        0x8000FF, // violet
    )

    val PRESET_COLORS: List<Pair<Int, String>> = listOf(
        0xFF0000 to "红",
        0x00FF00 to "绿",
        0x0000FF to "蓝",
        0x00FFFF to "青",
        0xFFFF00 to "黄",
        0xFF00FF to "品红",
        0xFF8000 to "橙",
        0xFFFFFF to "白",
    )

    val IMAX_LABELS = listOf("5 mA", "10 mA", "15 mA", "30 mA")

    /** 仅 iQOO Z10x（ro.product.model=V2445A，ro.vivo.market.name=iQOO Z10x）启用。 */
    fun isSupportedDevice(): Boolean {
        val model = Build.MODEL.orEmpty()
        return model.equals("V2445A", ignoreCase = true) ||
            model.contains("iQOO Z10x", ignoreCase = true) ||
            model.contains("V2445A", ignoreCase = true)
    }

    /**
     * AW2027 驱动把毫秒换算成 4 位时间档位。
     * 分段与 `aw2027_set_blink_param` 的 time_convert 完全一致。
     */
    fun timeToNibble(ms: Int): Int = when {
        ms < 130 -> 0
        ms < 260 -> 1
        ms < 380 -> 2
        ms < 510 -> 3
        ms < 770 -> 4
        ms < 1040 -> 5
        ms < 1600 -> 6
        ms < 2100 -> 7
        ms < 2600 -> 8
        ms < 3100 -> 9
        ms < 4200 -> 10
        ms < 5200 -> 11
        ms < 6200 -> 12
        ms < 7300 -> 13
        ms < 8300 -> 14
        else -> 15
    }

    /** 把颜色按 0..15 电流等级缩放，得到 R/G/B 三个通道的 4 位电流值（0..15）。 */
    fun channelCurrents(color: Int, level: Int): Triple<Int, Int, Int> {
        val lv = level.coerceIn(0, 15)
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        fun cur(c: Int) = ((c * lv + 127) / 255).coerceIn(0, 15)
        return Triple(cur(r), cur(g), cur(b))
    }

    fun buildCommand(config: BreathConfig): String {
        val dir = NODE_DIR
        val (r, g, b) = channelCurrents(config.color, config.level)
        val imax = config.imax.coerceIn(0, 3)
        return when (config.mode) {
            BreathMode.OFF ->
                "${stopDreamLoopCommand()} && cd $dir && echo 0 > led_on && echo 0 > led_breath && " +
                    "echo '0 0 0' > led_on_multi && echo '0 0 0' > led_breath_multi && echo OK"
            BreathMode.CONSTANT -> buildString {
                append(stopDreamLoopCommand()).append(" && cd $dir && ")
                append("echo 0 > led_breath && echo '0 0 0' > led_breath_multi && ")
                append("echo 0 > led_on && echo '255 255 255' > led_on_multi && ")
                append(regWrite(0x31, b)).append(" && ")
                append(regWrite(0x32, r)).append(" && ")
                append(regWrite(0x33, g)).append(" && ")
                // 驱动的 multi 路径会把 0x04 重置为 1，所以 IMAX 必须最后写。
                append("echo $imax > aw_imax && echo OK")
            }
            BreathMode.BREATHING -> buildBreathingCommand(config, rainbow = false)
            BreathMode.DREAM -> buildBreathingCommand(config, rainbow = true)
        }
    }

    private fun buildBreathingCommand(config: BreathConfig, rainbow: Boolean): String = buildString {
        val color = if (rainbow) DREAM_COLORS.first() else config.color
        val (r, g, b) = channelCurrents(color, config.level)
        val rise = timeToNibble(config.riseMs)
        val hold = timeToNibble(config.holdMs)
        val fall = timeToNibble(config.fallMs)
        val off = timeToNibble(config.offMs)
        val cycle = if (rainbow) 0 else config.cycle.coerceIn(0, 15)
        val t0 = (rise shl 4) or hold
        val t1 = (fall shl 4) or off
        val imax = config.imax.coerceIn(0, 3)
        append(stopDreamLoopCommand()).append(" && cd $NODE_DIR && ")
        append("echo 0 > led_on && echo '0 0 0' > led_on_multi && ")
        append("echo 0 > led_breath && echo '255 255 255' > led_breath_multi && ")
        append("echo '30 00' > reg && ")
        append(regWrite(0x31, 0x10 or b)).append(" && ")
        append(regWrite(0x32, 0x10 or r)).append(" && ")
        append(regWrite(0x33, 0x10 or g))
        for (ch in 0..2) {
            val base = 0x37 + ch * 3
            append(" && ").append(regWrite(base, t0))
            append(" && ").append(regWrite(base + 1, t1))
            append(" && ").append(regWrite(base + 2, cycle))
        }
        append(" && echo '30 07' > reg && echo $imax > aw_imax")
        if (rainbow) append(" && ").append(buildDreamLoopCommand(config.level))
        else append(" && echo OK")
    }

    /** Keep the hardware breath timing intact; a detached root loop snaps only the RGB current registers. */
    private fun buildDreamLoopCommand(level: Int): String = buildString {
        append("mkdir -p /data/local/tmp && { nohup sh -c 'dir=$NODE_DIR\n")
        append(": betteriqoo_dream_rgb_loop\nwhile :; do\n")
        DREAM_COLORS.forEach { color ->
            val (r, g, b) = channelCurrents(color, level)
            append("  echo \"${hex2(0x32)} ${hex2(0x10 or r)}\" > \"${'$'}dir/reg\"\n")
            append("  echo \"${hex2(0x33)} ${hex2(0x10 or g)}\" > \"${'$'}dir/reg\"\n")
            append("  echo \"${hex2(0x31)} ${hex2(0x10 or b)}\" > \"${'$'}dir/reg\"\n")
            append("  sleep $DREAM_COLOR_DELAY\n")
        }
        append("done' </dev/null >/dev/null 2>&1 & echo ${'$'}! > $DREAM_PID_FILE; } && ")
        append("sleep 0.1 && kill -0 ${'$'}(cat $DREAM_PID_FILE) 2>/dev/null && echo OK")
    }

    private fun stopDreamLoopCommand(): String = """
        if [ -f $DREAM_PID_FILE ]; then
            kill ${'$'}(cat $DREAM_PID_FILE) 2>/dev/null
            rm -f $DREAM_PID_FILE
        fi
    """.trimIndent()

    private fun regWrite(addr: Int, value: Int): String =
        "echo '${hex2(addr)} ${hex2(value)}' > reg"

    fun readRegistersCommand(): String = "cat $NODE_DIR/reg"

    fun readPinsCommand(): String = "cat $NODE_DIR/iic_int_rst"

    fun writeRegisterCommand(addr: Int, value: Int): String =
        "cd $NODE_DIR && echo '${hex2(addr)} ${hex2(value)}' > reg && cat reg"

    fun hex2(value: Int): String = (value and 0xFF).toString(16).padStart(2, '0')
}

internal fun AppSettings.toBreathConfig(): BreathConfig = BreathConfig(
    mode = breathMode,
    color = breathColor,
    level = breathLevel,
    imax = breathImax,
    riseMs = breathRiseMs,
    holdMs = breathHoldMs,
    fallMs = breathFallMs,
    offMs = breathOffMs,
    cycle = breathCycle,
)
