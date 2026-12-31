package com.hasan.bankmode;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.accessibility.AccessibilityManager;

import java.util.Locale;

/** Speaks through the running screen reader, with a spoken fallback if none is on. */
final class Announcer {

    private static TextToSpeech tts;
    private static boolean ttsReady;

    static void say(Context ctx, View anchor, String text) {
        if (text == null || text.isEmpty()) return;
        AccessibilityManager am =
                (AccessibilityManager) ctx.getSystemService(Context.ACCESSIBILITY_SERVICE);
        boolean reader = am != null && am.isEnabled();
        if (reader && anchor != null) {
            anchor.announceForAccessibility(text);
            return;
        }
        speak(ctx.getApplicationContext(), text);
    }

    private static void speak(Context app, String text) {
        try {
            if (tts == null) {
                tts = new TextToSpeech(app, status -> {
                    ttsReady = status == TextToSpeech.SUCCESS;
                    if (ttsReady) {
                        try {
                            tts.setLanguage(new Locale("ar"));
                        } catch (Throwable ignored) {
                        }
                    }
                });
                return;
            }
            if (ttsReady) {
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "bm");
            }
        } catch (Throwable ignored) {
        }
    }

    private Announcer() {
    }
}
