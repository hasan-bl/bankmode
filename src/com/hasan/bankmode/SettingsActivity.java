package com.hasan.bankmode;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class SettingsActivity extends Activity {

    private LinearLayout list;
    private Button bankButton;
    private Switch autoSwitch;
    private TextView usageNote;
    private boolean updating;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("الإعدادات");
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        fillServices();
        updateBankButton();
        updateUsageNote();
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));

        TextView title = new TextView(this);
        title.setText("الإعدادات");
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(16));
        root.addView(title);

        TextView perm = new TextView(this);
        perm.setTextSize(17);
        perm.setText("هذا التطبيق يحتاج إذناً واحداً لمرة واحدة من شيزوكو أو من الكمبيوتر، "
                + "ليتمكن من تشغيل وإيقاف خدمات إمكانية الوصول. الإذن يبقى بعد ذلك ولا يتكرر.");
        perm.setPadding(0, 0, 0, dp(20));
        root.addView(perm);

        TextView h1 = new TextView(this);
        h1.setText("الخدمات التي تُوقف في وضع البنك");
        h1.setTextSize(20);
        h1.setPadding(0, 0, 0, dp(8));
        root.addView(h1);

        TextView h1note = new TextView(this);
        h1note.setTextSize(16);
        h1note.setText("علّم التطبيقات التي تريد إيقاف خدمة إمكانية الوصول فيها أثناء وضع البنك. "
                + "TalkBack لا يُوقف أبداً، فهو الذي يبقى معك في وضع البنك.");
        h1note.setPadding(0, 0, 0, dp(8));
        root.addView(h1note);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        TextView h2 = new TextView(this);
        h2.setText("تطبيق البنك");
        h2.setTextSize(20);
        h2.setPadding(0, dp(24), 0, dp(8));
        root.addView(h2);

        bankButton = new Button(this);
        bankButton.setTextSize(18);
        bankButton.setAllCaps(false);
        bankButton.setOnClickListener(v -> pickBank());
        root.addView(bankButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView h3 = new TextView(this);
        h3.setText("التبديل التلقائي");
        h3.setTextSize(20);
        h3.setPadding(0, dp(24), 0, dp(8));
        root.addView(h3);

        autoSwitch = new Switch(this);
        autoSwitch.setText("بدّل تلقائياً عند فتح تطبيق البنك");
        autoSwitch.setTextSize(18);
        autoSwitch.setOnCheckedChangeListener((v, checked) -> onAutoChanged(checked));
        root.addView(autoSwitch);

        usageNote = new TextView(this);
        usageNote.setTextSize(16);
        usageNote.setPadding(0, dp(8), 0, 0);
        root.addView(usageNote);

        Button back = new Button(this);
        back.setText("رجوع");
        back.setTextSize(18);
        back.setAllCaps(false);
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(28);
        root.addView(back, lp);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        return scroll;
    }

    private void fillServices() {
        list.removeAllViews();
        Set<String> sel = Prefs.selectedPackages(this);
        List<A11y.Svc> all = A11y.installed(this);
        int shown = 0;
        for (A11y.Svc s : all) {
            if (A11y.TALKBACK_PKG.equals(s.pkg())) continue;
            CheckBox cb = new CheckBox(this);
            cb.setText(s.title());
            cb.setTextSize(18);
            cb.setChecked(sel == null || sel.contains(s.pkg()));
            cb.setTag(s.pkg());
            cb.setOnCheckedChangeListener((v, checked) -> saveSelection());
            list.addView(cb);
            shown++;
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setTextSize(17);
            empty.setText("لا توجد تطبيقات أخرى فيها خدمة إمكانية وصول على هذا الجهاز.");
            list.addView(empty);
        }
    }

    private void saveSelection() {
        Set<String> chosen = new LinkedHashSet<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            if (v instanceof CheckBox) {
                CheckBox cb = (CheckBox) v;
                if (cb.isChecked() && cb.getTag() instanceof String) {
                    chosen.add((String) cb.getTag());
                }
            }
        }
        Prefs.setSelectedPackages(this, chosen);
    }

    private void updateBankButton() {
        String label = Prefs.bankLabel(this);
        bankButton.setText(label == null ? "لم يُحدَّد تطبيق البنك — اضغط للاختيار" : "تطبيق البنك: " + label);
    }

    private void pickBank() {
        final List<String> labels = new ArrayList<>();
        final List<String> packages = new ArrayList<>();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = getPackageManager().queryIntentActivities(main, 0);
        for (ResolveInfo ri : ris) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            if (packages.contains(pkg)) continue;
            String label;
            try {
                label = String.valueOf(ri.loadLabel(getPackageManager()));
            } catch (Throwable t) {
                label = pkg;
            }
            labels.add(label);
            packages.add(pkg);
        }
        List<String> order = new ArrayList<>(labels);
        Collections.sort(order, String.CASE_INSENSITIVE_ORDER);
        final String[] items = order.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("اختر تطبيق البنك")
                .setItems(items, (d, which) -> {
                    int idx = labels.indexOf(items[which]);
                    if (idx >= 0) {
                        Prefs.setBank(this, packages.get(idx), labels.get(idx));
                        updateBankButton();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private boolean hasUsageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            if (ops == null) return false;
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void updateUsageNote() {
        boolean on = Prefs.autoSwitch(this);
        updating = true;
        autoSwitch.setChecked(on);
        updating = false;
        if (!on) {
            usageNote.setText("عند تشغيله: ينتقل التطبيق إلى وضع البنك عند فتح تطبيق البنك، ويعود عند الخروج منه.");
            return;
        }
        if (Prefs.bankPackage(this) == null) {
            usageNote.setText("اختر تطبيق البنك أولاً.");
        } else if (!hasUsageAccess()) {
            usageNote.setText("يحتاج هذا الخيار إذن الوصول إلى الاستخدام. اضغط هنا لمنحه.");
            usageNote.setOnClickListener(v -> openUsageSettings());
        } else {
            usageNote.setText("التبديل التلقائي جاهز.");
            usageNote.setOnClickListener(null);
        }
    }

    private void openUsageSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    private void onAutoChanged(boolean checked) {
        if (updating) return;
        if (checked && Prefs.bankPackage(this) == null) {
            autoSwitch.setChecked(false);
            Toast.makeText(this, "اختر تطبيق البنك أولاً", Toast.LENGTH_LONG).show();
            return;
        }
        Prefs.setAutoSwitch(this, checked);
        if (checked) {
            if (!hasUsageAccess()) openUsageSettings();
            WatchService.start(this);
        } else {
            WatchService.stop(this);
        }
        updateUsageNote();
    }
}
