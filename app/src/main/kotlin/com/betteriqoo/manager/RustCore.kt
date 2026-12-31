package com.betteriqoo.manager

import android.util.Log

/**
 * JNI bridge to the Rust core (`libbetteriqoo_core.so`).
 *
 * Every call falls back to the Kotlin implementation when the native library is unavailable
 * or throws, so the app keeps working on ABIs without a prebuilt `.so`.
 */
internal object RustCore {
    private const val TAG = "RustCore"

    val available: Boolean by lazy {
        runCatching { System.loadLibrary("betteriqoo_core") }
            .onSuccess { Log.i(TAG, "libbetteriqoo_core loaded") }
            .onFailure { Log.w(TAG, "libbetteriqoo_core unavailable: ${it.message}") }
            .isSuccess
    }

    external fun nativeRunShell(command: String, root: Boolean, timeoutSecs: Long): String

    external fun nativeRootAvailable(): Boolean

    external fun nativeParseBypass(text: String): Array<String>?

    external fun nativeParseKeepSoc(raw: String): Float

    external fun nativeParseProps(text: String): Array<String>?

    private inline fun <T> nativeCall(name: String, block: () -> T): T? {
        if (!available) return null
        return runCatching(block)
            .onFailure { Log.w(TAG, "$name failed: ${it.javaClass.simpleName}: ${it.message}") }
            .getOrNull()
    }

    fun runShell(command: String, root: Boolean, timeoutSecs: Long): String? =
        nativeCall("runShell") { nativeRunShell(command, root, timeoutSecs) }

    fun rootAvailable(): Boolean? =
        nativeCall("rootAvailable") { nativeRootAvailable() }

    fun parseBypass(text: String): Array<String>? =
        nativeCall("parseBypass") { nativeParseBypass(text) }

    fun parseKeepSoc(raw: String): Float? =
        nativeCall("parseKeepSoc") { nativeParseKeepSoc(raw) }?.takeIf { it >= 0f }

    fun parseProps(text: String): Array<String>? =
        nativeCall("parseProps") { nativeParseProps(text) }
}
