package com.hasan.bankmode.diag;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.provider.Settings;
import android.util.Log;
import android.view.accessibility.AccessibilityManager;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Read-only collection of the accessibility state. Never writes a setting. */
final class Diag {

    static final String TAG = "BankModeDiag";
    static final String TALKBACK_PKG = "com.google.android.marvin.talkback";

    private static final String KEY_SERVICES = "enabled_accessibility_services";
    private static final String KEY_ENABLED = "accessibility_enabled";

    static final class Section {
        final String title;
        final String body;

        Section(String title, String body) {
            this.title = title;
            this.body = body;
        }
    }

    static final class Svc {
        String pkg;
        String cls;
        String label;
        String componentState;
        String appState;
        boolean inSettings;
        String bound;
        String process;
    }

    private static String rawServices(Context c) {
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), KEY_SERVICES);
            return s == null ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    private static String rawEnabled(Context c) {
        try {
            return String.valueOf(Settings.Secure.getInt(c.getContentResolver(), KEY_ENABLED, -1));
        } catch (Throwable t) {
            return "تعذّرت القراءة";
        }
    }

    private static String componentState(Context c, ComponentName cn) {
        try {
            switch (c.getPackageManager().getComponentEnabledSetting(cn)) {
                case PackageManager.COMPONENT_ENABLED_STATE_ENABLED:
                    return "مفعّل صراحة";
                case PackageManager.COMPONENT_ENABLED_STATE_DISABLED:
                    return "معطّل صراحة";
                case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER:
                    return "معطّل من المستخدم";
                case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED:
                    return "معطّل حتى الاستخدام";
                default:
                    return "افتراضي";
            }
        } catch (Throwable t) {
            return "غير معروف";
        }
    }

    private static String appState(Context c, String pkg) {
        try {
            switch (c.getPackageManager().getApplicationEnabledSetting(pkg)) {
                case PackageManager.COMPONENT_ENABLED_STATE_ENABLED:
                    return "التطبيق مفعّل صراحة";
                case PackageManager.COMPONENT_ENABLED_STATE_DISABLED:
                    return "التطبيق معطّل صراحة";
                case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER:
                    return "التطبيق معطّل من المستخدم";
                case PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED:
                    return "التطبيق معطّل حتى الاستخدام";
                default:
                    return "التطبيق افتراضي";
            }
        } catch (Throwable t) {
            return "التطبيق غير معروف";
        }
    }

    private static boolean appEnabled(Context c, String pkg) {
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            return ai.enabled;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String sh(String cmd) {
        try {
            String r = Shell.exec(cmd);
            return r == null ? "" : r.trim();
        } catch (Throwable t) {
            return "ERR " + t.getClass().getSimpleName();
        }
    }

    static List<Section> collect(Context c) {
        List<Section> out = new ArrayList<>();
        String raw = rawServices(c);
        String enabledFlag = rawEnabled(c);

        Set<ComponentName> enabledSet = new LinkedHashSet<>();
        for (String part : raw.split(":")) {
            if (part.isEmpty()) continue;
            ComponentName cn = ComponentName.unflattenFromString(part);
            if (cn != null) enabledSet.add(cn);
        }

        boolean shizuku = Shell.permitted();
        String dumpsys = shizuku ? sh("dumpsys accessibility") : "";
        boolean dumpsysOk = shizuku && !dumpsys.startsWith("ERR") && !dumpsys.startsWith("EXIT");
        String boundBlock = "";
        if (dumpsysOk) {
            int i = dumpsys.indexOf("Bound services");
            if (i < 0) i = dumpsys.indexOf("bound services");
            if (i >= 0) {
                int end = dumpsys.indexOf("\n\n\n", i);
                boundBlock = (end > i ? dumpsys.substring(i, end) : dumpsys.substring(i));
                if (boundBlock.length() > 6000) boundBlock = boundBlock.substring(0, 6000);
            }
        }

        // 1. raw state
        out.add(new Section("القراءة الخام من إعدادات النظام",
                "enabled_accessibility_services:\n" + (raw.isEmpty() ? "(فارغ)" : raw)
                        + "\n\naccessibility_enabled: " + enabledFlag
                        + "\n\nعدد الخدمات في النص: " + enabledSet.size()));

        // 2. installed services
        List<Svc> svcs = new ArrayList<>();
        AccessibilityManager am =
                (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
        List<AccessibilityServiceInfo> infos = am == null ? null
                : am.getInstalledAccessibilityServiceList();
        StringBuilder sb = new StringBuilder();
        int n = 0;
        if (infos != null) {
            for (AccessibilityServiceInfo info : infos) {
                if (info == null || info.getResolveInfo() == null) continue;
                ServiceInfo si = info.getResolveInfo().serviceInfo;
                if (si == null) continue;
                Svc s = new Svc();
                s.pkg = si.packageName;
                s.cls = si.name;
                ComponentName cn = new ComponentName(s.pkg, s.cls);
                try {
                    CharSequence l = si.loadLabel(c.getPackageManager());
                    s.label = l == null ? s.pkg : l.toString();
                } catch (Throwable t) {
                    s.label = s.pkg;
                }
                s.componentState = componentState(c, cn);
                s.appState = appState(c, s.pkg);
                s.inSettings = enabledSet.contains(cn);
                String flat = cn.flattenToString();
                String shortForm = s.pkg + "/." + shortClass(s.cls);
                if (!dumpsysOk) {
                    s.bound = "غير معروف، لا وصول إلى dumpsys";
                } else if (dumpsys.contains(flat) || dumpsys.contains(shortForm)) {
                    s.bound = boundBlock.contains(flat) || boundBlock.contains(shortForm)
                            ? "نعم، في Bound services" : "مذكور في dumpsys لكن ليس في Bound services";
                } else {
                    s.bound = "لا";
                }
                s.process = shizuku ? (sh("pidof " + s.pkg).isEmpty() ? "غير حيّة" : "حيّة") : "غير معروف";
                svcs.add(s);
                n++;
                sb.append("(").append(n).append(") ").append(s.label).append('\n')
                        .append("    الحزمة: ").append(s.pkg).append('\n')
                        .append("    الفئة: ").append(s.cls).append('\n')
                        .append("    المكوّن: ").append(flat).append('\n')
                        .append("    حالة المكوّن: ").append(s.componentState).append('\n')
                        .append("    حالة التطبيق: ").append(s.appState).append('\n')
                        .append("    مفعّلة في الإعدادات الآن: ").append(s.inSettings ? "نعم" : "لا").append('\n')
                        .append("    Bound services: ").append(s.bound).append('\n')
                        .append("    العملية: ").append(s.process).append("\n\n");
            }
        }
        out.add(new Section("كل خدمة إمكانية وصول مثبتة (" + n + ")", sb.toString()));

        // 3. enabled entries vs installed
        StringBuilder eb = new StringBuilder();
        for (ComponentName cn : enabledSet) {
            boolean known = false;
            for (Svc s : svcs) {
                if (s.pkg.equals(cn.getPackageName()) && s.cls.equals(cn.getClassName())) {
                    known = true;
                    break;
                }
            }
            eb.append("• ").append(cn.flattenToString())
                    .append(known ? "  ← خدمة مثبتة" : "  ← لا تطابق أي خدمة مثبتة")
                    .append('\n');
        }
        if (enabledSet.isEmpty()) eb.append("(لا شيء مفعّل)\n");
        out.add(new Section("المفعّل الآن، سطراً سطراً", eb.toString()));

        // 4. bound services raw
        out.add(new Section("Bound services من dumpsys accessibility",
                !shizuku ? "تعذّر: شيزوكو غير متاح أو الإذن غير ممنوح."
                        : (!dumpsysOk ? "تعذّر تشغيل dumpsys: " + firstLine(dumpsys)
                        : (boundBlock.isEmpty() ? "لم أجد قسم Bound services في المخرجات." : boundBlock))));

        // 5. what the old build would write
        ComponentName tb = null;
        for (Svc s : svcs) {
            if (TALKBACK_PKG.equals(s.pkg)) {
                tb = new ComponentName(s.pkg, s.cls);
                break;
            }
        }
        // Default selection is everything except TalkBack, so bank mode kept nothing else.
        Set<ComponentName> target = new LinkedHashSet<>();
        if (tb != null) target.add(tb);
        StringBuilder wb = new StringBuilder();
        wb.append("قاعدة النسخة 1.0: تحتفظ فقط بالخدمات غير المؤشَّرة، والافتراضي أن كل شيء مؤشَّر ما عدا TalkBack.\n\n");
        wb.append("TalkBack الذي كانت النسخة 1.0 ستستخدمه:\n")
                .append(tb == null ? "(لم تجد حزمة " + TALKBACK_PKG + " بين الخدمات المثبتة)"
                        : tb.flattenToString())
                .append("\n\n");
        wb.append("ما كانت ستكتبه في وضع البنك:\n")
                .append(target.isEmpty() ? "(فارغ)" : join(target)).append("\n\n");
        wb.append("ما كانت ستكتبه عند الرجوع (النص الحالي كما هو):\n")
                .append(raw.isEmpty() ? "(فارغ)" : raw).append("\n");
        out.add(new Section("ما كانت النسخة 1.0 ستكتبه", wb.toString()));

        // persist
        StringBuilder all = new StringBuilder();
        for (Section s : out) {
            all.append("== ").append(s.title).append('\n').append(s.body).append('\n');
            for (String line : (s.title + "\n" + s.body).split("\n")) {
                Log.i(TAG, line);
            }
        }
        try {
            File f = new File(c.getFilesDir(), "diag.txt");
            FileOutputStream fo = new FileOutputStream(f, false);
            fo.write(all.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Throwable ignored) {
        }
        return out;
    }

    static String join(Set<ComponentName> set) {
        StringBuilder sb = new StringBuilder();
        for (ComponentName cn : set) {
            if (sb.length() > 0) sb.append(':');
            sb.append(cn.flattenToString());
        }
        return sb.toString();
    }

    private static String shortClass(String cls) {
        int i = cls.lastIndexOf('.');
        return i >= 0 ? cls.substring(i + 1) : cls;
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int i = s.indexOf('\n');
        return i > 0 ? s.substring(0, i) : s;
    }

    private Diag() {
    }
}
