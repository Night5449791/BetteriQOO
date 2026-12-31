package com.betteriqoo.manager

/**
 * JNI bridge to the Rust core (`libbetteriqoo_core.so`).
 *
 * Every call falls back to the Kotlin implementation when the native library is unavailable
 * or throws, so the app keeps working on ABIs without a prebuilt `.so`.
 */
internal object RustCore {
    val available: Boolean by lazy {
        runCatching { System.loadLibrary("betteriqoo_core") }.isSuccess
    }

    external fun nativeRunShell(command: String, root: Boolean, timeoutSecs: Long): String

    external fun nativeRootAvailable(): Boolean

    external fun nativeParseBypass(text: String): Array<String>?

    external fun nativeParseKeepSoc(raw: String): Float

    external fun nativeParseProps(text: String): Array<String>?

    fun runShell(command: String, root: Boolean, timeoutSecs: Long): String? =
        if (available) runCatching { nativeRunShell(command, root, timeoutSecs) }.getOrNull() else null

    fun rootAvailable(): Boolean? =
        if (available) runCatching { nativeRootAvailable() }.getOrNull() else null

    fun parseBypass(text: String): Array<String>? =
        if (available) runCatching { nativeParseBypass(text) }.getOrNull() else null

    fun parseKeepSoc(raw: String): Float? =
        if (available) {
            runCatching { nativeParseKeepSoc(raw) }.getOrNull()?.takeIf { it >= 0f }
        } else {
            null
        }

    fun parseProps(text: String): Array<String>? =
        if (available) runCatching { nativeParseProps(text) }.getOrNull() else null
}
