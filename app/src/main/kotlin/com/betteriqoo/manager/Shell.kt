package com.betteriqoo.manager

import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/** Process runner shared by the app and the Shizuku shell UserService. */
object Shell {
    data class Result(val exit: Int, val output: String)

    fun exec(command: String, root: Boolean, timeoutSeconds: Long = 25): Result {
        val argv = if (root) arrayOf("su", "-c", command) else arrayOf("sh", "-c", command)
        var process: Process? = null
        return try {
            val builder = ProcessBuilder(*argv)
            builder.redirectErrorStream(true)
            val p = builder.start()
            process = p
            val buffer = ByteArrayOutputStream()
            val reader = Thread {
                try {
                    p.inputStream.use { input ->
                        val chunk = ByteArray(8192)
                        while (true) {
                            val n = input.read(chunk)
                            if (n <= 0) break
                            buffer.write(chunk, 0, n)
                        }
                    }
                } catch (_: Throwable) {
                }
            }.apply {
                isDaemon = true
                start()
            }
            val finished = p.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                p.destroyForcibly()
                p.waitFor(2, TimeUnit.SECONDS)
            }
            reader.join(1500)
            var output = buffer.toString(Charsets.UTF_8)
            if (!finished) output += "\n[timeout after ${timeoutSeconds}s]"
            Result(if (finished) p.exitValue() else 124, output)
        } catch (t: Throwable) {
            process?.destroyForcibly()
            Result(127, "[${t.javaClass.simpleName}] ${t.message}")
        }
    }

    fun run(command: String, root: Boolean): String {
        RustCore.runShell(command, root, 25)?.let { return it }
        val result = exec(command, root)
        var out = result.output.trim()
        if (result.exit != 0) {
            if (out.isNotEmpty()) out += "\n"
            out += "[exit ${result.exit}]"
        }
        return out
    }

    fun rootAvailable(): Boolean {
        RustCore.rootAvailable()?.let { return it }
        val result = exec("id", true, 8)
        return result.exit == 0 && result.output.contains("uid=0")
    }
}
