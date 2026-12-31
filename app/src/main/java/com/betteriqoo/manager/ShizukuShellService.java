package com.betteriqoo.manager;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** Shizuku UserService: runs shell commands as the Shizuku shell user (uid 2000). */
public class ShizukuShellService extends Service {
    private final IShellService.Stub binder = new IShellService.Stub() {
        @Override
        public String runShell(String command) {
            Shell.Result result = Shell.exec(command, false, 25);
            String out = result.output == null ? "" : result.output;
            if (result.exit != 0) {
                out += "\n[exit " + result.exit + "]";
            }
            return out;
        }

        @Override
        public int getUid() {
            return android.os.Process.myUid();
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}
