package com.oxsdk.local;

import android.content.Context;
import android.os.SystemClock;
import com.google.gson.JsonObject;

/** Offline preview for the standalone game. No network, telemetry or paid ads. */
public final class OxSDK {
    private static long lastShown = -1;
    private OxSDK() {}

    public static void init(Context context, String mode, String config, String events, boolean demo) {}
    public static void setGameLevel(int level) {}
    public static void pause(boolean paused) {}
    public static void finish(boolean won) {}
    public static void mistake() {}
    public static void trackHint(JsonObject data) {}
    public static void refresh() {}
    public static String status() { return "离线演示 · 不连接服务器"; }

    public static String requestDemo(String placement) {
        if (!"inter_level_win".equals(placement)) return "no_match";
        if (lastShown >= 0 && SystemClock.elapsedRealtime() - lastShown < 60000) return "cooldown";
        return "allow/本地通关演示";
    }

    public static void displayed(boolean shown) {
        if (shown) lastShown = SystemClock.elapsedRealtime();
    }
}
