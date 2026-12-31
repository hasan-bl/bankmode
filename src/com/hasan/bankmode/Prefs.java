package com.hasan.bankmode;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashSet;
import java.util.Set;

final class Prefs {
    private static final String FILE = "bank_mode";

    static final int MODE_NORMAL = 0;
    static final int MODE_BANK = 1;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static int mode(Context c) {
        return sp(c).getInt("mode", MODE_NORMAL);
    }

    static void setMode(Context c, int mode) {
        sp(c).edit().putInt("mode", mode).apply();
    }

    /** null means "not chosen yet" = everything except TalkBack. */
    static Set<String> selectedPackages(Context c) {
        Set<String> s = sp(c).getStringSet("selected", null);
        return s == null ? null : new LinkedHashSet<>(s);
    }

    static void setSelectedPackages(Context c, Set<String> s) {
        sp(c).edit().putStringSet("selected", new LinkedHashSet<>(s)).apply();
    }

    static String bankPackage(Context c) {
        return sp(c).getString("bank_pkg", null);
    }

    static String bankLabel(Context c) {
        return sp(c).getString("bank_label", null);
    }

    static void setBank(Context c, String pkg, String label) {
        sp(c).edit().putString("bank_pkg", pkg).putString("bank_label", label).apply();
    }

    static boolean autoSwitch(Context c) {
        return sp(c).getBoolean("auto", false);
    }

    static void setAutoSwitch(Context c, boolean on) {
        sp(c).edit().putBoolean("auto", on).apply();
    }

    static boolean hasSaved(Context c) {
        return sp(c).getBoolean("saved_valid", false);
    }

    static String savedServices(Context c) {
        return sp(c).getString("saved_services", "");
    }

    static boolean savedEnabled(Context c) {
        return sp(c).getBoolean("saved_enabled", true);
    }

    static void saveState(Context c, String services, boolean enabled) {
        sp(c).edit()
                .putString("saved_services", services == null ? "" : services)
                .putBoolean("saved_enabled", enabled)
                .putBoolean("saved_valid", true)
                .apply();
    }

    static void clearSaved(Context c) {
        sp(c).edit().putBoolean("saved_valid", false).apply();
    }
}
