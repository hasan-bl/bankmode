package com.hasan.bankmode;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/** Watches the foreground app when automatic switching is on. */
public class WatchService extends Service {

    private static final String CHANNEL = "bank_mode_watch";
    private static final int NOTIF_ID = 11;
    private static final long PERIOD_MS = 1200;

    private volatile boolean running;
    private Thread worker;
    private boolean busy;
    private int awayCount;

    static void start(Context c) {
        Intent i = new Intent(c, WatchService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable ignored) {
        }
    }

    static void stop(Context c) {
        try {
            c.stopService(new Intent(c, WatchService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Prefs.autoSwitch(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(NOTIF_ID, notification());
        if (!running) {
            running = true;
            worker = new Thread(this::loop, "bank-mode-watch");
            worker.setDaemon(true);
            worker.start();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification notification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL,
                    "التبديل التلقائي لوضع البنك", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setContentTitle("مبدّل وضع البنك")
                .setContentText("التبديل التلقائي يعمل")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setOngoing(true);
        return b.build();
    }

    private void loop() {
        while (running) {
            try {
                step();
            } catch (Throwable ignored) {
            }
            try {
                Thread.sleep(PERIOD_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void step() {
        if (busy) return;
        String bank = Prefs.bankPackage(this);
        if (bank == null) return;
        if (!A11y.canWrite(this)) return;
        String top = topPackage();
        if (top == null) return;
        boolean inBank = top.equals(bank);
        boolean inUs = top.equals(getPackageName());
        int mode = Prefs.mode(this);

        if (mode == Prefs.MODE_NORMAL && inBank) {
            busy = true;
            try {
                Engine.Result r = Engine.enter(this);
                if (r.ok()) {
                    Engine.forceStop(this, bank);
                    try {
                        Thread.sleep(400);
                    } catch (InterruptedException ignored) {
                    }
                    Engine.launch(this, bank);
                }
            } finally {
                busy = false;
            }
            awayCount = 0;
            return;
        }

        if (mode == Prefs.MODE_BANK) {
            if (inBank || inUs) {
                awayCount = 0;
            } else {
                awayCount++;
                if (awayCount >= 3) {
                    awayCount = 0;
                    busy = true;
                    try {
                        Engine.leave(this);
                    } finally {
                        busy = false;
                    }
                }
            }
        }
    }

    private String topPackage() {
        try {
            UsageStatsManager usm =
                    (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return null;
            long now = System.currentTimeMillis();
            UsageEvents ev = usm.queryEvents(now - 10000, now);
            if (ev == null) return null;
            UsageEvents.Event e = new UsageEvents.Event();
            String last = null;
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND
                        || e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                    last = e.getPackageName();
                }
            }
            return last;
        } catch (Throwable t) {
            return null;
        }
    }
}
