package com.betteriqoo.manager

import android.os.Build

internal enum class BreathMode(val label: String) {
    OFF("关闭"),
    CONSTANT("常亮"),
    BREATHING("呼吸灯"),
}

/**
 * iQOO Z10x（vivo V2445A）呼吸灯控制。
 *
 * 硬件节点：`/sys/class/leds/led_breathe_vivo`（aw2027_led 驱动，仅 root 可访问）。
 * - `led_on` 1/0：常亮 / 关闭
 * - `led_breath` 1/0：呼吸灯 / 关闭
 * - `led_on_multi`、`led_breath_multi`：三通道参数，关闭需写 `"0 0 0"`
 */
internal object BreathingLight {
    const val NODE_DIR = "/sys/class/leds/led_breathe_vivo"

    /** 仅 iQOO Z10x（ro.product.model=V2445A，ro.vivo.market.name=iQOO Z10x）启用。 */
    fun isSupportedDevice(): Boolean {
        val model = Build.MODEL.orEmpty()
        return model.equals("V2445A", ignoreCase = true) ||
            model.contains("iQOO Z10x", ignoreCase = true) ||
            model.contains("V2445A", ignoreCase = true)
    }

    fun buildCommand(mode: BreathMode): String {
        val dir = NODE_DIR
        return when (mode) {
            BreathMode.OFF ->
                "cd $dir && echo 0 > led_on && echo 0 > led_breath && " +
                    "echo '0 0 0' > led_on_multi && echo '0 0 0' > led_breath_multi && echo OK"
            BreathMode.CONSTANT ->
                "cd $dir && echo 0 > led_breath && echo '0 0 0' > led_breath_multi && " +
                    "echo '0 0 0' > led_on_multi && echo 1 > led_on && echo OK"
            BreathMode.BREATHING ->
                "cd $dir && echo 0 > led_on && echo '0 0 0' > led_on_multi && " +
                    "echo '0 0 0' > led_breath_multi && echo 1 > led_breath && echo OK"
        }
    }
}
