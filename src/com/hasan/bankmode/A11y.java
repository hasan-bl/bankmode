package com.hasan.bankmode;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Reads and writes the accessibility services state. */
final class A11y {

    static final String TALKBACK_PKG = "com.google.android.marvin.talkback";
    private static final String KEY_SERVICES = "enabled_accessibility_services";
    private static final String KEY_ENABLED = "accessibility_enabled";

    static final class Svc {
        final ComponentName component;
        final String appLabel;
        final String serviceLabel;

        Svc(ComponentName c, String appLabel, String serviceLabel) {
            this.component = c;
            this.appLabel = appLabel;
            this.serviceLabel = serviceLabel;
        }

        String flat() {
            return component.flattenToString();
        }

        String pkg() {
            return component.getPackageName();
        }

        String title() {
            if (serviceLabel != null && !serviceLabel.equals(appLabel)) {
                return appLabel + " — " + serviceLabel;
            }
            return appLabel;
        }
    }

    private static AccessibilityManager am(Context c) {
        return (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
    }

    static List<Svc> installed(Context c) {
        List<Svc> list = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        AccessibilityManager m = am(c);
        if (m == null) return list;
        List<AccessibilityServiceInfo> infos = m.getInstalledAccessibilityServiceList();
        if (infos == null) return list;
        Set<String> seen = new LinkedHashSet<>();
        for (AccessibilityServiceInfo info : infos) {
            if (info == null || info.getResolveInfo() == null) continue;
            android.content.pm.ServiceInfo si = info.getResolveInfo().serviceInfo;
            if (si == null) continue;
            ComponentName cn = new ComponentName(si.packageName, si.name);
            if (!seen.add(cn.flattenToString())) continue;
            String appLabel;
            try {
                appLabel = String.valueOf(si.applicationInfo.loadLabel(pm));
            } catch (Throwable t) {
                appLabel = si.packageName;
            }
            String svcLabel = null;
            try {
                CharSequence cs = si.loadLabel(pm);
                if (cs != null) svcLabel = cs.toString();
            } catch (Throwable ignored) {
            }
            list.add(new Svc(cn, appLabel, svcLabel));
        }
        return list;
    }

    static ComponentName talkBack(Context c) {
        for (Svc s : installed(c)) {
            if (TALKBACK_PKG.equals(s.pkg())) return s.component;
        }
        return null;
    }

    static boolean talkBackUsable(Context c) {
        ComponentName cn = talkBack(c);
        if (cn == null) return false;
        try {
            int state = c.getPackageManager().getComponentEnabledSetting(cn);
            return state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        } catch (Throwable t) {
            return true;
        }
    }

    static Set<ComponentName> enabled(Context c) {
        Set<ComponentName> out = new LinkedHashSet<>();
        String raw;
        try {
            raw = Settings.Secure.getString(c.getContentResolver(), KEY_SERVICES);
        } catch (Throwable t) {
            return out;
        }
        if (raw == null) return out;
        for (String part : raw.split(":")) {
            if (part.isEmpty()) continue;
            ComponentName cn = ComponentName.unflattenFromString(part);
            if (cn != null) out.add(cn);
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

    static boolean globallyEnabled(Context c) {
        try {
            return Settings.Secure.getInt(c.getContentResolver(), KEY_ENABLED, 0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean canWrite(Context c) {
        if (c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED) {
            return true;
        }
        return Shell.permitted();
    }

    private static boolean safe(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9') || ch == '.' || ch == '_' || ch == '/'
                    || ch == ':';
            if (!ok) return false;
        }
        return true;
    }

    static boolean write(Context c, String services, boolean enabled) {
        String value = services == null ? "" : services;
        if (!safe(value)) return false;
        if (c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED) {
            try {
                Settings.Secure.putString(c.getContentResolver(), KEY_SERVICES, value);
                Settings.Secure.putInt(c.getContentResolver(), KEY_ENABLED, enabled ? 1 : 0);
                return true;
            } catch (Throwable ignored) {
            }
        }
        if (Shell.permitted()) {
            try {
                String cmd = "settings put secure " + KEY_SERVICES + " '" + value + "'"
                        + " && settings put secure " + KEY_ENABLED + " " + (enabled ? 1 : 0);
                String r = Shell.exec(cmd);
                return !r.startsWith("EXIT");
            } catch (Throwable t) {
                return false;
            }
        }
        return false;
    }

    /** True when the given service is actually enabled and bound right now. */
    static boolean isRunning(Context c, ComponentName cn) {
        AccessibilityManager m = am(c);
        if (m == null || !m.isEnabled()) return false;
        List<AccessibilityServiceInfo> infos =
                m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        if (infos == null) return false;
        for (AccessibilityServiceInfo info : infos) {
            if (info == null || info.getResolveInfo() == null) continue;
            android.content.pm.ServiceInfo si = info.getResolveInfo().serviceInfo;
            if (si == null) continue;
            if (si.packageName.equals(cn.getPackageName()) && si.name.equals(cn.getClassName())) {
                return true;
            }
        }
        return false;
    }

    /** True when any accessibility service at all is running. */
    static boolean anyRunning(Context c) {
        AccessibilityManager m = am(c);
        if (m == null || !m.isEnabled()) return false;
        List<AccessibilityServiceInfo> infos =
                m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        return infos != null && !infos.isEmpty();
    }

    static boolean waitUntilRunning(Context c, ComponentName cn, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        int hits = 0;
        while (System.currentTimeMillis() < end) {
            if (isRunning(c, cn)) {
                hits++;
                if (hits >= 2) return true;
            } else {
                hits = 0;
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

    static boolean waitUntilAnyRunning(Context c, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        int hits = 0;
        while (System.currentTimeMillis() < end) {
            if (anyRunning(c)) {
                hits++;
                if (hits >= 2) return true;
            } else {
                hits = 0;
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

    private A11y() {
    }
}
