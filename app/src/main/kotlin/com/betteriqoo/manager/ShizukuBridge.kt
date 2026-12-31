package com.betteriqoo.manager

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Shizuku permission + UserService shell bridge. */
object ShizukuBridge {
    private const val PERMISSION_REQUEST = 4242
    private var appContext: Context? = null
    private var shellService: IShellService? = null
    private var userServiceArgs: Shizuku.UserServiceArgs? = null
    private var connection: ServiceConnection? = null

    @Volatile
    var onPermissionResult: (() -> Unit)? = null

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        runCatching {
            Shizuku.addBinderReceivedListenerSticky { }
            Shizuku.addBinderDeadListener { shellService = null }
            Shizuku.addRequestPermissionResultListener { _, _ -> onPermissionResult?.invoke() }
        }
    }

    fun ping(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean = runCatching {
        ping() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun isReady(): Boolean = runCatching {
        hasPermission() && Shizuku.getUid() == android.os.Process.SHELL_UID
    }.getOrDefault(false)

    fun status(): String {
        if (!ping()) return "not running"
        return runCatching {
            val uid = "uid=${Shizuku.getUid()}"
            val ver = "v=${Shizuku.getVersion()}"
            if (Shizuku.getUid() != android.os.Process.SHELL_UID) {
                return "not shell uid ($uid)"
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return "permission required ($uid, $ver)"
            }
            "ready ($uid, $ver)"
        }.getOrElse { "error: ${it.javaClass.simpleName}" }
    }

    fun requestPermission(): Boolean = runCatching {
        if (ping() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(PERMISSION_REQUEST)
            true
        } else {
            false
        }
    }.getOrDefault(false)

    @Synchronized
    private fun bindShellService(): Boolean {
        if (shellService != null) return true
        val context = appContext ?: return false
        if (!isReady()) return false
        val latch = CountDownLatch(1)
        return try {
            val args = userServiceArgs ?: Shizuku.UserServiceArgs(
                ComponentName(context, ShizukuShellService::class.java)
            )
                .daemon(false)
                .processNameSuffix("shell")
                .debuggable(false)
                .version(1)
                .also { userServiceArgs = it }
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    shellService = runCatching { IShellService.Stub.asInterface(binder) }.getOrNull()
                    latch.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    shellService = null
                }
            }
            connection = conn
            Shizuku.bindUserService(args, conn)
            latch.await(8, TimeUnit.SECONDS)
            shellService != null
        } catch (_: Throwable) {
            shellService = null
            false
        }
    }

    /** Returns null when Shizuku is unavailable or the UserService could not connect. */
    @Synchronized
    fun runShell(command: String): String? {
        if (!bindShellService()) return null
        return try {
            shellService?.runShell(command)
        } catch (_: Throwable) {
            shellService = null
            null
        }
    }

    @Synchronized
    fun unbind() {
        runCatching {
            val args = userServiceArgs
            val conn = connection
            if (args != null && conn != null) Shizuku.unbindUserService(args, conn, true)
        }
        connection = null
        shellService = null
    }
}
