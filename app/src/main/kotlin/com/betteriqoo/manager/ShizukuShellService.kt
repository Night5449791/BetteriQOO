package com.betteriqoo.manager

import android.app.Service
import android.content.Intent
import android.os.IBinder

/** Shizuku UserService: runs shell commands as the Shizuku shell user (uid 2000). */
class ShizukuShellService : Service() {
    private val binder = object : IShellService.Stub() {
        override fun runShell(command: String): String {
            val result = Shell.exec(command, false, 25)
            var out = result.output
            if (result.exit != 0) out += "\n[exit ${result.exit}]"
            return out
        }

        override fun getUid(): Int = android.os.Process.myUid()
    }

    override fun onBind(intent: Intent?): IBinder = binder
}
