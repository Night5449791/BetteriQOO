package com.betteriqoo.manager

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import org.lsposed.hiddenapibypass.HiddenApiBypass

class BetterIqooApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PredictiveBack.apply(this, AppSettingsStore.load(this).predictiveBack)
    }
}

/** Toggles Android 14+ predictive back via the hidden ApplicationInfo setter (same approach as KernelSU). */
internal object PredictiveBack {
    private const val EXEMPTION =
        "Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback"

    fun apply(context: Context, enable: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        runCatching { HiddenApiBypass.addHiddenApiExemptions(EXEMPTION) }
        runCatching {
            val method = ApplicationInfo::class.java.getDeclaredMethod(
                "setEnableOnBackInvokedCallback",
                Boolean::class.javaPrimitiveType,
            )
            method.isAccessible = true
            method.invoke(context.applicationInfo, enable)
        }
    }
}
