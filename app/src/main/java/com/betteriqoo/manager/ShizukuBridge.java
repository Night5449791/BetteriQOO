package com.betteriqoo.manager;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/** Shizuku permission + UserService shell bridge. */
public final class ShizukuBridge {
    private static final int PERMISSION_REQUEST = 4242;
    private static Context appContext;
    private static IShellService shellService;
    private static Shizuku.UserServiceArgs userServiceArgs;
    private static ServiceConnection connection;

    private ShizukuBridge() {}

    public static synchronized void init(Context context) {
        if (appContext != null) return;
        appContext = context.getApplicationContext();
        try {
            Shizuku.addBinderReceivedListenerSticky(() -> {});
            Shizuku.addBinderDeadListener(() -> { shellService = null; });
            Shizuku.addRequestPermissionResultListener((requestCode, grantResult) -> {});
        } catch (Throwable ignored) {
        }
    }

    public static boolean ping() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasPermission() {
        try {
            return ping() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isReady() {
        try {
            return hasPermission() && Shizuku.getUid() == android.os.Process.SHELL_UID;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String status() {
        if (!ping()) return "not running";
        try {
            String uid = "uid=" + Shizuku.getUid();
            String ver = "v=" + Shizuku.getVersion();
            if (Shizuku.getUid() != android.os.Process.SHELL_UID) {
                return "not shell uid (" + uid + ")";
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return "permission required (" + uid + ", " + ver + ")";
            }
            return "ready (" + uid + ", " + ver + ")";
        } catch (Throwable t) {
            return "error: " + t.getClass().getSimpleName();
        }
    }

    public static void requestPermission() {
        try {
            if (ping() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(PERMISSION_REQUEST);
            }
        } catch (Throwable ignored) {
        }
    }

    private static synchronized boolean bindShellService() {
        if (shellService != null) return true;
        if (appContext == null || !isReady()) return false;
        CountDownLatch latch = new CountDownLatch(1);
        try {
            if (userServiceArgs == null) {
                userServiceArgs = new Shizuku.UserServiceArgs(
                        new ComponentName(appContext, ShizukuShellService.class))
                        .daemon(false)
                        .processNameSuffix("shell")
                        .debuggable(false)
                        .version(1);
            }
            connection = new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder binder) {
                    try {
                        shellService = IShellService.Stub.asInterface(binder);
                    } catch (Throwable ignored) {
                    }
                    latch.countDown();
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    shellService = null;
                }
            };
            Shizuku.bindUserService(userServiceArgs, connection);
            latch.await(8, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
            shellService = null;
        }
        return shellService != null;
    }

    /** Returns null when Shizuku is unavailable or the UserService could not connect. */
    public static synchronized String runShell(String command) {
        if (!bindShellService()) return null;
        try {
            return shellService.runShell(command);
        } catch (Throwable t) {
            shellService = null;
            return null;
        }
    }

    public static synchronized void unbind() {
        try {
            if (connection != null && userServiceArgs != null) {
                Shizuku.unbindUserService(userServiceArgs, connection, true);
            }
        } catch (Throwable ignored) {
        }
        connection = null;
        shellService = null;
    }
}
