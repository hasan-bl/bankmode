package com.hasan.bankmode.diag;

import android.app.Application;
import rikka.shizuku.ShizukuProvider;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        try {
            ShizukuProvider.enableMultiProcessSupport(false);
        } catch (Throwable ignored) {
        }
    }
}
