package com.betteriqoo.manager

internal enum class MotionTool(val label: String) {
    HWUI_ACCEL("硬件合成加速"),
    HIGH_TEMP_BRIGHTNESS("解除高温降亮度"),
    GPU_FULL("满血显卡"),
}

/**
 * Motion 的三个性能工具（命令取自 Motion 1.1 `ScreensKt.TOOL_COMMANDS` 解密结果）。
 *
 * 执行前逐条检查 key 是否存在于当前设备：
 * - `settings put/delete`：`settings get <ns> <key>` 返回 `null` 视为不存在，跳过；
 * - `setprop`：`getprop` 列表中存在 `[key]:` 行视为存在，否则跳过。
 * 因此不同机型上缺失的键不会被写入。
 */
internal object MotionTweaks {
    private val COMMANDS: Map<MotionTool, Pair<List<String>, List<String>>> = mapOf(
        MotionTool.HWUI_ACCEL to (
            listOf(
                "setprop debug.sf.hw 1",
                "setprop debug.sf.latch_unsignaled 1",
            ) to listOf(
                "setprop debug.sf.hw 0",
                "setprop debug.sf.latch_unsignaled 0",
            )
        ),
        MotionTool.HIGH_TEMP_BRIGHTNESS to (
            listOf(
                "settings put system pem_htp_level 0",
                "settings put system brightness_for_pem 0",
                "settings put system lock_screen_bright_on 1",
            ) to listOf(
                "settings delete system pem_htp_level",
                "settings delete system brightness_for_pem",
                "settings delete system lock_screen_bright_on",
            )
        ),
        MotionTool.GPU_FULL to (
            listOf(
                "settings put system vivo_virtual_graphics_card_v2_placeholder_3 1",
                "settings put system vivo_virtual_graphics_card_v2_placeholder_4 1",
                "settings put system vivo_virtual_graphics_card_v2_placeholder_2 1",
                "settings put system fast_motion_effect_engine 1",
                "settings put system rapid_respond_dynamic_effects_schema 1",
                "settings put system falcon_graphics_engine 1",
                "settings put system vivoGraphicLinksCollaborationEngineController 1",
                "settings put system graphic_links_collaboration_engine 1",
                "settings put system vivo_graphic_links_collaboration_engine_summary 1",
                "settings put system vsync_frame_sync 1",
                "settings put system vivo_graphic_multithreading 1",
                "settings put system vivo_graphics_pre_rendering 1",
            ) to listOf(
                "settings delete system falcon_graphics_engine",
                "settings delete system vivoGraphicLinksCollaborationEngineController",
                "settings delete system graphic_links_collaboration_engine",
                "settings delete system vivo_graphic_links_collaboration_engine_summary",
                "settings delete system vivo_v_sync_frame_sync",
                "settings delete system vsync_frame_sync",
                "settings delete system vivo_sr_status",
                "settings delete system vivo_graphic_multithreading",
                "settings delete system vivo_graphics_pre_rendering",
                "settings delete system vivo_virtual_graphics_card_v2_placeholder_3",
                "settings delete system vivo_virtual_graphics_card_v2_placeholder_4",
                "settings delete system vivo_virtual_graphics_card_v2_placeholder_2",
                "settings delete system fast_motion_effect_engine",
                "settings delete system rapid_respond_dynamic_effects_schema",
            )
        ),
    )

    fun buildScript(tool: MotionTool, enable: Boolean): String {
        val commands = COMMANDS.getValue(tool).let { (on, off) -> if (enable) on else off }
        val script = StringBuilder()
        script.append("ok=0; sk=0; fail=0; ")
        for (raw in commands) {
            val command = raw.trim()
            when {
                command.startsWith("settings put ") -> {
                    val parts = command.split(Regex("\\s+"), limit = 5)
                    if (parts.size < 5) continue
                    val ns = parts[2]
                    val key = parts[3]
                    val value = parts[4]
                    script.append("if [ \"\$(settings get $ns $key)\" != \"null\" ]; then ")
                    script.append("if settings put $ns $key ${shellQuote(value)} >/dev/null 2>&1; then ok=\$((ok+1)); else fail=\$((fail+1)); fi; ")
                    script.append("else sk=\$((sk+1)); fi; ")
                }
                command.startsWith("settings delete ") -> {
                    val parts = command.split(Regex("\\s+"), limit = 4)
                    if (parts.size < 4) continue
                    val ns = parts[2]
                    val key = parts[3]
                    script.append("if [ \"\$(settings get $ns $key)\" != \"null\" ]; then ")
                    script.append("if settings delete $ns $key >/dev/null 2>&1; then ok=\$((ok+1)); else fail=\$((fail+1)); fi; ")
                    script.append("else sk=\$((sk+1)); fi; ")
                }
                command.startsWith("setprop ") -> {
                    val parts = command.split(Regex("\\s+"), limit = 3)
                    if (parts.size < 3) continue
                    val key = parts[1]
                    val value = parts[2]
                    val pattern = "^\\[" + Regex.escape(key) + "\\]:"
                    script.append("if getprop | grep -q ${shellQuote(pattern)}; then ")
                    script.append("if setprop $key ${shellQuote(value)} >/dev/null 2>&1; then ok=\$((ok+1)); else fail=\$((fail+1)); fi; ")
                    script.append("else sk=\$((sk+1)); fi; ")
                }
            }
        }
        script.append("echo \"已执行 \$ok 项，跳过 \$sk 项（设备上不存在的键）\"")
        script.append("; if [ \"\$fail\" -gt 0 ]; then echo \"[error] 有 \$fail 项执行失败\"; fi")
        return script.toString()
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
