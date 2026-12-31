package com.hasan.bankmode;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import java.util.LinkedHashSet;
import java.util.Set;

/** The bank-mode switch itself. */
final class Engine {

    static final int OK = 0;
    static final int NO_PERMISSION = 1;
    static final int NO_TALKBACK = 2;
    static final int WRITE_FAILED = 3;
    static final int TALKBACK_FAILED = 4;
    static final int RESTORE_FAILED = 5;

    static final class Result {
        final int code;
        final String message;

        Result(int code, String message) {
            this.code = code;
            this.message = message;
        }

        boolean ok() {
            return code == OK;
        }
    }

    private static Set<ComponentName> parse(String raw) {
        Set<ComponentName> out = new LinkedHashSet<>();
        if (raw == null) return out;
        for (String part : raw.split(":")) {
            if (part.isEmpty()) continue;
            ComponentName cn = ComponentName.unflattenFromString(part);
            if (cn != null) out.add(cn);
        }
        return out;
    }

    private static boolean waitAnyOf(Context c, Set<ComponentName> set, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            for (ComponentName cn : set) {
                if (A11y.isRunning(c, cn)) return true;
            }
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    static Result enter(Context c) {
        if (!A11y.canWrite(c)) {
            return new Result(NO_PERMISSION, "لا يوجد إذن لتغيير خدمات إمكانية الوصول.");
        }
        ComponentName tb = A11y.talkBack(c);
        if (tb == null) {
            return new Result(NO_TALKBACK, "TalkBack غير مثبّت على الجهاز، لن أوقف أي خدمة حتى لا تبقى بلا صوت.");
        }
        if (!A11y.talkBackUsable(c)) {
            return new Result(NO_TALKBACK, "TalkBack مثبّت لكنه معطّل من إعدادات النظام، لن أوقف أي خدمة.");
        }

        Set<ComponentName> before = A11y.enabled(c);
        boolean beforeEnabled = A11y.globallyEnabled(c);
        if (Prefs.mode(c) != Prefs.MODE_BANK || !Prefs.hasSaved(c)) {
            Prefs.saveState(c, A11y.join(before), beforeEnabled);
        }

        Set<String> selected = Prefs.selectedPackages(c);
        Set<ComponentName> target = new LinkedHashSet<>();
        for (ComponentName cn : before) {
            if (cn.equals(tb)) continue;
            boolean off = selected == null || selected.contains(cn.getPackageName());
            if (!off) target.add(cn);
        }
        target.add(tb);

        if (!A11y.write(c, A11y.join(target), true)) {
            return new Result(WRITE_FAILED, "فشل تغيير الإعدادات. تحقّق من إذن شيزوكو.");
        }
        if (!A11y.waitUntilRunning(c, tb, 9000)) {
            A11y.write(c, A11y.join(before), beforeEnabled);
            A11y.waitUntilAnyRunning(c, 6000);
            return new Result(TALKBACK_FAILED,
                    "لم يتأكد تشغيل TalkBack، فأعدت الوضع السابق. لم أفتح تطبيق البنك.");
        }
        Prefs.setMode(c, Prefs.MODE_BANK);
        return new Result(OK, "وضع البنك. أوقفت الخدمات المختارة وشغّلت TalkBack.");
    }

    static Result leave(Context c) {
        if (!A11y.canWrite(c)) {
            return new Result(NO_PERMISSION, "لا يوجد إذن لتغيير خدمات إمكانية الوصول.");
        }
        ComponentName tb = A11y.talkBack(c);
        Set<ComponentName> saved = parse(Prefs.savedServices(c));

        if (!Prefs.hasSaved(c) || saved.isEmpty()) {
            if (tb == null) {
                return new Result(RESTORE_FAILED, "لا توجد خدمة قارئ يمكن تشغيلها.");
            }
            if (!A11y.anyRunning(c)) {
                A11y.write(c, tb.flattenToString(), true);
                A11y.waitUntilRunning(c, tb, 9000);
            }
            Prefs.setMode(c, Prefs.MODE_NORMAL);
            return new Result(OK, "رجعنا إلى الوضع العادي. أبقيت TalkBack يعمل.");
        }

        if (!A11y.write(c, A11y.join(saved), true)) {
            return new Result(WRITE_FAILED, "فشل إرجاع الإعدادات. تحقّق من إذن شيزوكو.");
        }
        if (!waitAnyOf(c, saved, 9000)) {
            if (tb != null) {
                A11y.write(c, tb.flattenToString(), true);
                A11y.waitUntilRunning(c, tb, 9000);
            }
            Prefs.setMode(c, Prefs.MODE_NORMAL);
            return new Result(RESTORE_FAILED,
                    "لم أستطع التأكد من عودة الخدمات السابقة، فأبقيت TalkBack يعمل حتى لا تبقى بلا صوت.");
        }
        Prefs.setMode(c, Prefs.MODE_NORMAL);
        Prefs.clearSaved(c);
        return new Result(OK, "رجعنا إلى الوضع العادي. شغّلت الخدمات السابقة ومنها جيشو.");
    }

    static void forceStop(Context c, String pkg) {
        if (pkg == null || !Shell.permitted()) return;
        try {
            Shell.exec("am force-stop " + pkg);
        } catch (Throwable ignored) {
        }
    }

    static boolean launch(Context c, String pkg) {
        if (pkg == null) return false;
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private Engine() {
    }
}
