package com.hasan.bankmode;

import java.io.InputStream;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/** Runs commands as the shell user through Shizuku. */
final class Shell {

    static boolean serviceRunning() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean permitted() {
        try {
            return serviceRunning() && Shizuku.checkSelfPermission() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    static String exec(String cmd) throws Exception {
        IShizukuService svc = IShizukuService.Stub.asInterface(Shizuku.getBinder());
        if (svc == null) throw new IllegalStateException("no shizuku service");
        IRemoteProcess p = svc.newProcess(new String[]{"sh", "-c", cmd}, null, null);
        StringBuilder out = new StringBuilder();
        byte[] buf = new byte[4096];
        int n;
        java.io.InputStream in =
                new android.os.ParcelFileDescriptor.AutoCloseInputStream(p.getInputStream());
        while ((n = in.read(buf)) > 0) out.append(new String(buf, 0, n));
        java.io.InputStream err =
                new android.os.ParcelFileDescriptor.AutoCloseInputStream(p.getErrorStream());
        while ((n = err.read(buf)) > 0) out.append(new String(buf, 0, n));
        int code = p.waitFor();
        return code == 0 ? out.toString() : ("EXIT " + code + ": " + out);
    }
}
