package com.hasan.bankmode.diag;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    private static final int REQ_SHIZUKU = 7301;

    private LinearLayout list;
    private TextView status;
    private Button grantButton;
    private Button copyButton;
    private String fullText = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Runnable> pending = new ArrayList<>();
    private boolean speaking;

    private final Shizuku.OnRequestPermissionResultListener listener =
            (requestCode, grantResult) -> {
                if (requestCode == REQ_SHIZUKU) load();
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("تشخيص مبدّل وضع البنك");
        setContentView(buildUi());
        try {
            Shizuku.addRequestPermissionResultListener(listener);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        stopSpeaking();
        try {
            Shizuku.removeRequestPermissionResultListener(listener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView title = new TextView(this);
        title.setText("تشخيص مبدّل وضع البنك 0.9");
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(8));
        heading(title);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setTextSize(16);
        sub.setText("هذه نسخة قراءة فقط. لا تغيّر أي إعداد على الجهاز.");
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 0, 0, dp(12));
        root.addView(sub);

        status = new TextView(this);
        status.setTextSize(17);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(0, 0, 0, dp(10));
        root.addView(status);

        grantButton = new Button(this);
        grantButton.setText("منح إذن شيزوكو لقراءة dumpsys");
        grantButton.setAllCaps(false);
        grantButton.setTextSize(17);
        grantButton.setOnClickListener(v -> askShizuku());
        root.addView(grantButton);

        Button refresh = new Button(this);
        refresh.setText("تحديث القراءة");
        refresh.setAllCaps(false);
        refresh.setTextSize(17);
        refresh.setOnClickListener(v -> load());
        root.addView(refresh);

        copyButton = new Button(this);
        copyButton.setText("نسخ التقرير كاملاً");
        copyButton.setAllCaps(false);
        copyButton.setTextSize(18);
        copyButton.setOnClickListener(v -> copyReport());
        root.addView(copyButton);

        Button speak = new Button(this);
        speak.setText("قراءة التقرير بالصوت");
        speak.setAllCaps(false);
        speak.setTextSize(18);
        speak.setOnClickListener(v -> {
            if (speaking) {
                stopSpeaking();
            } else {
                speakAll();
            }
        });
        root.addView(speak);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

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

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void askShizuku() {
        try {
            if (!Shell.serviceRunning()) {
                status.setText("شيزوكو لا يعمل. افتح تطبيق شيزوكو وشغّله، ثم ارجع واضغط الزر مرة أخرى.");
                announce(status.getText().toString());
                return;
            }
            Shizuku.requestPermission(REQ_SHIZUKU);
            status.setText("وافق على طلب شيزوكو.");
        } catch (Throwable t) {
            status.setText("تعذّر طلب إذن شيزوكو: " + t.getClass().getSimpleName());
        }
    }

    private void load() {
        status.setText("أقرأ الحالة الآن.");
        grantButton.setVisibility(Shell.permitted() ? View.GONE : View.VISIBLE);
        new Thread(() -> {
            final List<Diag.Section> sections = Diag.collect(this);
            final StringBuilder all = new StringBuilder();
            all.append("تشخيص مبدّل وضع البنك 0.9\n");
            all.append("الحزمة: ").append(getPackageName()).append('\n');
            all.append("الجهاز: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                    .append(", أندرويد ").append(Build.VERSION.RELEASE)
                    .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n\n");
            for (Diag.Section s : sections) {
                all.append("== ").append(s.title).append('\n').append(s.body).append('\n');
            }
            all.append("== شيزوكو\n");
            all.append(Shell.serviceRunning() ? "يعمل\n" : "لا يعمل\n");
            all.append(Shell.permitted() ? "الإذن ممنوح\n" : "الإذن غير ممنوح\n");
            runOnUiThread(() -> {
                fullText = all.toString();
                list.removeAllViews();
                for (Diag.Section s : sections) {
                    TextView h = new TextView(this);
                    h.setText(s.title);
                    h.setTextSize(19);
                    h.setPadding(0, dp(16), 0, dp(4));
                    heading(h);
                    list.addView(h);

                    TextView b = new TextView(this);
                    b.setText(s.body);
                    b.setTextSize(15);
                    b.setTypeface(Typeface.MONOSPACE);
                    b.setTextDirection(View.TEXT_DIRECTION_LTR);
                    b.setTextIsSelectable(true);
                    b.setPadding(0, 0, 0, dp(6));
                    list.addView(b);
                }
                status.setText("التقرير جاهز. اضغط نسخ التقرير كاملاً وأرسله.");
            });
        }).start();
    }

    private void copyReport() {
        if (fullText.isEmpty()) {
            Toast.makeText(this, "التقرير لم يُقرأ بعد", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("تشخيص", fullText));
        }
        status.setText("نُسخ التقرير. الصقه في المحادثة.");
        announce("نُسخ التقرير كاملاً. الصقه في المحادثة.");
    }

    private void announce(String text) {
        View anchor = copyButton;
        if (anchor != null) anchor.announceForAccessibility(text);
    }

    private void speakAll() {
        if (fullText.isEmpty()) {
            announce("التقرير لم يُقرأ بعد.");
            return;
        }
        speaking = true;
        List<String> chunks = chunk(fullText);
        for (int i = 0; i < chunks.size(); i++) {
            final String part = chunks.get(i);
            Runnable r = () -> {
                if (!speaking) return;
                announce(part);
            };
            pending.add(r);
            handler.postDelayed(r, i * 4200L);
        }
        Runnable stop = () -> speaking = false;
        pending.add(stop);
        handler.postDelayed(stop, chunks.size() * 4200L + 1000L);
    }

    private void stopSpeaking() {
        speaking = false;
        for (Runnable r : pending) handler.removeCallbacks(r);
        pending.clear();
    }

    private static List<String> chunk(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String line : text.split("\n")) {
            if (cur.length() + line.length() > 280) {
                if (cur.length() > 0) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
                if (line.length() > 280) {
                    for (int i = 0; i < line.length(); i += 280) {
                        out.add(line.substring(i, Math.min(line.length(), i + 280)));
                    }
                    continue;
                }
            }
            cur.append(line).append('\n');
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
}
