package com.hasan.bankmode;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    private static final int REQ_SHIZUKU = 4211;

    private TextView status;
    private TextView message;
    private TextView note;
    private Button mainButton;
    private Button grantButton;
    private boolean busy;

    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (requestCode, grantResult) -> {
                if (requestCode != REQ_SHIZUKU) return;
                if (grantResult == 0) {
                    grantSelf();
                } else {
                    announce("لم يُمنح إذن شيزوكو. افتح تطبيق شيزوكو ثم اضغط زر منح الإذن من جديد.");
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("مبدّل وضع البنك");
        setContentView(buildUi());
        try {
            Shizuku.addRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permissionListener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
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
        title.setText("مبدّل وضع البنك");
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(12));
        heading(title);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(20);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 0, 0, dp(20));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);

        message = new TextView(this);
        message.setTextSize(18);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, 0, 0, dp(16));
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(message);

        mainButton = new Button(this);
        mainButton.setTextSize(24);
        mainButton.setMinHeight(dp(160));
        mainButton.setAllCaps(false);
        mainButton.setOnClickListener(v -> onMainPressed());
        root.addView(mainButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(180)));

        note = new TextView(this);
        note.setTextSize(17);
        note.setPadding(0, dp(20), 0, dp(10));
        note.setVisibility(View.GONE);
        root.addView(note);

        grantButton = new Button(this);
        grantButton.setText("منح الإذن الآن");
        grantButton.setTextSize(19);
        grantButton.setAllCaps(false);
        grantButton.setVisibility(View.GONE);
        grantButton.setOnClickListener(v -> onGrantPressed());
        root.addView(grantButton);

        Button settings = new Button(this);
        settings.setText("الإعدادات");
        settings.setTextSize(19);
        settings.setAllCaps(false);
        settings.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(24);
        root.addView(settings, lp);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        return scroll;
    }

    private static void heading(View v) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.setHeading(true);
                }
            }
        });
    }

    private void refresh() {
        boolean bank = Prefs.mode(this) == Prefs.MODE_BANK;
        if (bank) {
            status.setText("الوضع الحالي: وضع البنك");
            mainButton.setText("الرجوع إلى الوضع العادي");
        } else {
            status.setText("الوضع الحالي: الوضع العادي");
            mainButton.setText("الانتقال إلى وضع البنك");
        }
        boolean ready = A11y.canWrite(this);
        note.setVisibility(ready ? View.GONE : View.VISIBLE);
        grantButton.setVisibility(ready ? View.GONE : View.VISIBLE);
        if (!ready) {
            note.setText(permissionSummary());
        }
        mainButton.setEnabled(!busy);
    }

    private String permissionSummary() {
        return "التطبيق يحتاج إذناً واحداً لمرة واحدة ليتمكن من تشغيل وإيقاف خدمات إمكانية الوصول. "
                + "اضغط زر منح الإذن الآن واتبع الخطوات.";
    }

    private void announce(String text) {
        if (message != null) message.setText(text);
        Announcer.say(this, mainButton, text);
    }

    private void onMainPressed() {
        if (busy) return;
        if (!A11y.canWrite(this)) {
            showPermissionSteps();
            return;
        }
        final boolean bank = Prefs.mode(this) == Prefs.MODE_BANK;
        busy = true;
        mainButton.setEnabled(false);
        announce(bank ? "لحظة، أعيد الوضع العادي." : "لحظة، أنتقل إلى وضع البنك.");
        new Thread(() -> {
            Engine.Result r = bank ? Engine.leave(this) : Engine.enter(this);
            runOnUiThread(() -> {
                busy = false;
                refresh();
                if (!bank && r.ok()) {
                    mainButton.postDelayed(() -> announce(r.message), 800);
                } else {
                    announce(r.message);
                }
                if (!r.ok()) {
                    if (r.code == Engine.NO_PERMISSION) showPermissionSteps();
                    return;
                }
                if (!bank) {
                    String pkg = Prefs.bankPackage(this);
                    if (pkg != null) {
                        mainButton.postDelayed(() -> {
                            if (!Engine.launch(this, pkg)) {
                                announce("لم أستطع فتح تطبيق البنك. تأكد من اختياره في الإعدادات.");
                            }
                        }, 1600);
                    }
                }
            });
        }).start();
    }

    private void onGrantPressed() {
        if (!Shell.serviceRunning()) {
            showPermissionSteps();
            return;
        }
        if (Shell.permitted()) {
            grantSelf();
            return;
        }
        try {
            Shizuku.requestPermission(REQ_SHIZUKU);
            announce("وافقت على طلب شيزوكو؟ اختر السماح.");
        } catch (Throwable t) {
            showPermissionSteps();
        }
    }

    private void grantSelf() {
        announce("جارٍ منح الإذن.");
        new Thread(() -> {
            String out = "";
            try {
                out = Shell.exec("pm grant com.hasan.bankmode android.permission.WRITE_SECURE_SETTINGS");
            } catch (Throwable t) {
                out = String.valueOf(t.getMessage());
            }
            final String result = out == null ? "" : out.trim();
            runOnUiThread(() -> {
                refresh();
                if (A11y.canWrite(this)) {
                    announce("تم منح الإذن. يمكنك الآن استخدام الزر الكبير.");
                } else {
                    announce("لم ينجح منح الإذن. " + result);
                }
            });
        }).start();
    }

    private void showPermissionSteps() {
        String text = "التطبيق يحتاج إذناً واحداً لمرة واحدة اسمه الإعدادات الآمنة، ليستطيع تشغيل وإيقاف خدمات إمكانية الوصول.\n\n"
                + "الطريقة الأولى، بدون كمبيوتر، عبر شيزوكو:\n"
                + "١. ثبّت تطبيق شيزوكو إن لم يكن مثبتاً.\n"
                + "٢. فعّل خيارات المطور ثم التصحيح اللاسلكي في إعدادات الجهاز.\n"
                + "٣. افتح شيزوكو واختر البدء عبر التصحيح اللاسلكي، واتبع ما يطلبه.\n"
                + "٤. ارجع إلى هذا التطبيق واضغط زر منح الإذن الآن، ثم اسمح لشيزوكو.\n\n"
                + "الطريقة الثانية، بكمبيوتر وكيبل:\n"
                + "وصّل الجهاز بالكمبيوتر وفعّل تصحيح أخطاء USB، ثم نفّذ الأمر التالي من نافذة الأوامر:";
        new AlertDialog.Builder(this)
                .setTitle("كيف تمنح الإذن")
                .setMessage(text)
                .setPositiveButton("نسخ أمر الكمبيوتر", (d, w) -> copyAdb())
                .setNegativeButton("حسناً", null)
                .show();
    }

    private void copyAdb() {
        String cmd = "adb shell pm grant com.hasan.bankmode "
                + "android.permission.WRITE_SECURE_SETTINGS";
        android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("adb", cmd));
        }
        Toast.makeText(this, "نُسخ الأمر", Toast.LENGTH_SHORT).show();
    }
}
