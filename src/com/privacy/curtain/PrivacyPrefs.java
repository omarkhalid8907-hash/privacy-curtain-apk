package com.privacy.curtain;

import android.content.Context;
import android.content.SharedPreferences;

public class PrivacyPrefs {
    private static final String PREF_NAME = "privacy_curtain_prefs";

    public static final int MODE_SIDES = 0;
    public static final int MODE_VIGNETTE = 1;
    public static final int MODE_STRIP = 2;
    public static final int MODE_FULL = 3;

    public static final int[] TINT_COLORS = new int[] {
        0x000000, // أسود خالص
        0x050B1C, // كحلي ليلي
        0x141820, // رمادي دخاني
        0x1C0E03  // دافئ للعين
    };

    public static final String[] TINT_NAMES = new String[] {
        "أسود",
        "كحلي",
        "رمادي",
        "دافئ"
    };

    public static final String[] MODE_NAMES = new String[] {
        "تعتيم الجناب",
        "إطار متدرج",
        "شريط قراءة",
        "شامل + جناب"
    };

    private static final String KEY_MODE = "mode";
    private static final String KEY_OPACITY = "opacity";
    private static final String KEY_SIDE_WIDTH = "side_width";
    private static final String KEY_STRIP_HEIGHT = "strip_height";
    private static final String KEY_STRIP_CENTER = "strip_center";
    private static final String KEY_SOFTNESS = "softness";
    private static final String KEY_MESH = "mesh_enabled";
    private static final String KEY_BUBBLE = "show_bubble";
    private static final String KEY_TOUCH_SAFE = "touch_safe";
    private static final String KEY_COLOR_INDEX = "color_index";
    private static final String KEY_RUNNING = "is_running";
    private static final String KEY_PAUSED = "is_paused";
    private static final String KEY_BUBBLE_Y = "bubble_y_pct";
    private static final String KEY_BUBBLE_RIGHT = "bubble_on_right";

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static int getMode(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_MODE, MODE_SIDES), MODE_SIDES, MODE_FULL);
    }

    public static void setMode(Context ctx, int mode) {
        prefs(ctx).edit().putInt(KEY_MODE, clamp(mode, MODE_SIDES, MODE_FULL)).apply();
    }

    public static int getOpacity(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_OPACITY, 78), 15, 98);
    }

    public static void setOpacity(Context ctx, int value) {
        prefs(ctx).edit().putInt(KEY_OPACITY, clamp(value, 15, 98)).apply();
    }

    public static int getSideWidth(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_SIDE_WIDTH, 28), 10, 44);
    }

    public static void setSideWidth(Context ctx, int value) {
        prefs(ctx).edit().putInt(KEY_SIDE_WIDTH, clamp(value, 10, 44)).apply();
    }

    public static int getStripHeight(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_STRIP_HEIGHT, 22), 10, 55);
    }

    public static void setStripHeight(Context ctx, int value) {
        prefs(ctx).edit().putInt(KEY_STRIP_HEIGHT, clamp(value, 10, 55)).apply();
    }

    public static int getStripCenter(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_STRIP_CENTER, 52), 10, 90);
    }

    public static void setStripCenter(Context ctx, int value) {
        prefs(ctx).edit().putInt(KEY_STRIP_CENTER, clamp(value, 10, 90)).apply();
    }

    public static int getSoftness(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_SOFTNESS, 55), 0, 100);
    }

    public static void setSoftness(Context ctx, int value) {
        prefs(ctx).edit().putInt(KEY_SOFTNESS, clamp(value, 0, 100)).apply();
    }

    public static boolean isMeshEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_MESH, true);
    }

    public static void setMeshEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_MESH, enabled).apply();
    }

    public static boolean isShowBubble(Context ctx) {
        return prefs(ctx).getBoolean(KEY_BUBBLE, true);
    }

    public static void setShowBubble(Context ctx, boolean show) {
        prefs(ctx).edit().putBoolean(KEY_BUBBLE, show).apply();
    }

    public static boolean isTouchSafe(Context ctx) {
        return prefs(ctx).getBoolean(KEY_TOUCH_SAFE, true);
    }

    public static void setTouchSafe(Context ctx, boolean safe) {
        prefs(ctx).edit().putBoolean(KEY_TOUCH_SAFE, safe).apply();
    }

    public static int getColorIndex(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_COLOR_INDEX, 0), 0, TINT_COLORS.length - 1);
    }

    public static void setColorIndex(Context ctx, int index) {
        prefs(ctx).edit().putInt(KEY_COLOR_INDEX, clamp(index, 0, TINT_COLORS.length - 1)).apply();
    }

    public static int getTintRgb(Context ctx) {
        return TINT_COLORS[getColorIndex(ctx)];
    }

    public static boolean isRunning(Context ctx) {
        return prefs(ctx).getBoolean(KEY_RUNNING, false);
    }

    public static void setRunning(Context ctx, boolean running) {
        prefs(ctx).edit().putBoolean(KEY_RUNNING, running).apply();
    }

    public static boolean isPaused(Context ctx) {
        return prefs(ctx).getBoolean(KEY_PAUSED, false);
    }

    public static void setPaused(Context ctx, boolean paused) {
        prefs(ctx).edit().putBoolean(KEY_PAUSED, paused).apply();
    }

    public static int getBubbleYPercent(Context ctx) {
        return clamp(prefs(ctx).getInt(KEY_BUBBLE_Y, 40), 10, 88);
    }

    public static void setBubbleYPercent(Context ctx, int yPct) {
        prefs(ctx).edit().putInt(KEY_BUBBLE_Y, clamp(yPct, 10, 88)).apply();
    }

    public static boolean isBubbleOnRight(Context ctx) {
        return prefs(ctx).getBoolean(KEY_BUBBLE_RIGHT, true);
    }

    public static void setBubbleOnRight(Context ctx, boolean onRight) {
        prefs(ctx).edit().putBoolean(KEY_BUBBLE_RIGHT, onRight).apply();
    }

    /**
     * Effective opacity (0.15f - 0.98f) respecting Android 12+ touch-safe cap (0.79f).
     * For full-screen overlays (VIGNETTE / FULL), always cap at 0.79f so user never locks touch.
     */
    public static float getEffectiveOpacity(Context ctx, boolean coversCenter) {
        float raw = getOpacity(ctx) / 100f;
        if (coversCenter || isTouchSafe(ctx)) {
            return Math.min(raw, 0.79f);
        }
        return Math.min(raw, 0.98f);
    }

    public static void applyPreset(Context ctx, int presetIndex) {
        SharedPreferences.Editor e = prefs(ctx).edit();
        switch (presetIndex) {
            case 0: // مواصلات - تعتيم قوي للجناب مع شبكة
                e.putInt(KEY_MODE, MODE_SIDES);
                e.putInt(KEY_OPACITY, 79);
                e.putInt(KEY_SIDE_WIDTH, 31);
                e.putInt(KEY_SOFTNESS, 32);
                e.putBoolean(KEY_MESH, true);
                e.putInt(KEY_COLOR_INDEX, 0);
                break;
            case 1: // مكتب - تدرج ناعم ومتوازن
                e.putInt(KEY_MODE, MODE_SIDES);
                e.putInt(KEY_OPACITY, 62);
                e.putInt(KEY_SIDE_WIDTH, 24);
                e.putInt(KEY_SOFTNESS, 72);
                e.putBoolean(KEY_MESH, false);
                e.putInt(KEY_COLOR_INDEX, 1);
                break;
            case 2: // ليلي - شامل + جناب بلون دافئ
                e.putInt(KEY_MODE, MODE_FULL);
                e.putInt(KEY_OPACITY, 72);
                e.putInt(KEY_SIDE_WIDTH, 26);
                e.putInt(KEY_SOFTNESS, 78);
                e.putBoolean(KEY_MESH, false);
                e.putInt(KEY_COLOR_INDEX, 3);
                break;
            case 3: // كلمة سر - شريط قراءة ضيق
                e.putInt(KEY_MODE, MODE_STRIP);
                e.putInt(KEY_OPACITY, 79);
                e.putInt(KEY_STRIP_HEIGHT, 18);
                e.putInt(KEY_SOFTNESS, 22);
                e.putBoolean(KEY_MESH, true);
                e.putInt(KEY_COLOR_INDEX, 0);
                break;
        }
        e.apply();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
