package com.privacy.curtain;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * Shared rendering engine for both the live system overlay windows and the in-app phone preview.
 */
public class PrivacyRenderer {

    public static final int ROLE_FULL_PREVIEW = 0;
    public static final int ROLE_LEFT_EDGE = 1;
    public static final int ROLE_RIGHT_EDGE = 2;
    public static final int ROLE_TOP_EDGE = 3;
    public static final int ROLE_BOTTOM_EDGE = 4;
    public static final int ROLE_FULL_WINDOW = 5;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint meshPaint = new Paint();
    private Bitmap meshBitmap;
    private BitmapShader meshShader;
    private int cachedMeshTint = -1;
    private int cachedMeshStep = -1;

    private int colorWithAlpha(int rgb, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    private void ensureMesh(int rgb, int stepPx, int meshAlpha) {
        int step = Math.max(3, stepPx);
        int keyColor = (meshAlpha << 24) | (rgb & 0x00FFFFFF);
        if (meshShader != null && cachedMeshTint == keyColor && cachedMeshStep == step) {
            return;
        }
        if (meshBitmap != null && !meshBitmap.isRecycled()) {
            meshBitmap.recycle();
        }
        int sz = step * 2;
        meshBitmap = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas bc = new Canvas(meshBitmap);
        Paint line = new Paint();
        line.setColor(colorWithAlpha(rgb, meshAlpha));
        line.setStrokeWidth(Math.max(1f, step * 0.42f));
        // Subtle horizontal micro-louvers + faint vertical cross pattern
        bc.drawLine(0, 0, sz, 0, line);
        bc.drawLine(0, step, sz, step, line);
        Paint vert = new Paint();
        vert.setColor(colorWithAlpha(rgb, meshAlpha / 2));
        vert.setStrokeWidth(1f);
        bc.drawLine(0, 0, 0, sz, vert);

        meshShader = new BitmapShader(meshBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        meshPaint.setShader(meshShader);
        cachedMeshTint = keyColor;
        cachedMeshStep = step;
    }

    /**
     * Draws an edge curtain window (LEFT/RIGHT/TOP/BOTTOM) using alpha 0..255 because
     * the hosting WindowManager.LayoutParams.alpha controls global obscuring opacity.
     */
    public void drawEdgeWindow(Canvas canvas, int w, int h, int role, int rgb,
                               int softnessPct, boolean meshEnabled, float density) {
        if (w <= 0 || h <= 0) return;

        float softRatio = Math.max(0f, Math.min(1f, softnessPct / 100f));
        // Stop where solid tint starts fading out (0 = instant fade across whole edge, 1 = solid all the way)
        float solidStop = 1.0f - (0.95f * softRatio);
        if (solidStop < 0.02f) solidStop = 0.02f;

        int solid = colorWithAlpha(rgb, 255);
        int mid = colorWithAlpha(rgb, (int) (255 * 0.65f));
        int clear = colorWithAlpha(rgb, 0);

        float[] stops;
        int[] colors;
        if (softnessPct <= 2) {
            stops = new float[] { 0f, 0.985f, 1f };
            colors = new int[] { solid, solid, clear };
        } else {
            float midStop = solidStop + (1f - solidStop) * 0.52f;
            stops = new float[] { 0f, solidStop, midStop, 1f };
            colors = new int[] { solid, solid, mid, clear };
        }

        Shader shader;
        switch (role) {
            case ROLE_LEFT_EDGE:
                shader = new LinearGradient(0, 0, w, 0, colors, stops, Shader.TileMode.CLAMP);
                break;
            case ROLE_RIGHT_EDGE:
                shader = new LinearGradient(w, 0, 0, 0, colors, stops, Shader.TileMode.CLAMP);
                break;
            case ROLE_TOP_EDGE:
                shader = new LinearGradient(0, 0, 0, h, colors, stops, Shader.TileMode.CLAMP);
                break;
            case ROLE_BOTTOM_EDGE:
                shader = new LinearGradient(0, h, 0, 0, colors, stops, Shader.TileMode.CLAMP);
                break;
            default:
                return;
        }

        paint.setShader(shader);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        if (meshEnabled) {
            int step = Math.max(3, Math.round(3.5f * density));
            ensureMesh(0x000000, step, 130);
            float meshExtent;
            if (role == ROLE_LEFT_EDGE) {
                meshExtent = w * Math.max(0.45f, solidStop + 0.15f);
                canvas.drawRect(0, 0, Math.min(w, meshExtent), h, meshPaint);
            } else if (role == ROLE_RIGHT_EDGE) {
                meshExtent = w * Math.max(0.45f, solidStop + 0.15f);
                canvas.drawRect(Math.max(0, w - meshExtent), 0, w, h, meshPaint);
            } else if (role == ROLE_TOP_EDGE) {
                meshExtent = h * Math.max(0.45f, solidStop + 0.15f);
                canvas.drawRect(0, 0, w, Math.min(h, meshExtent), meshPaint);
            } else if (role == ROLE_BOTTOM_EDGE) {
                meshExtent = h * Math.max(0.45f, solidStop + 0.15f);
                canvas.drawRect(0, Math.max(0, h - meshExtent), w, h, meshPaint);
            }
        }
    }

    /**
     * Draws a full-screen overlay (used for VIGNETTE, FULL, and also the in-app PhonePreviewView).
     * When maxAlpha01 < 1f (preview mode), scales all drawn alphas by maxAlpha01 directly.
     */
    public void drawFullOverlay(Canvas canvas, int w, int h, int mode, int rgb,
                                int sideWidthPct, int stripHeightPct, int stripCenterPct,
                                int softnessPct, boolean meshEnabled,
                                float maxAlpha01, float density, boolean isPreview) {
        if (w <= 0 || h <= 0) return;

        int maxA = Math.max(0, Math.min(255, Math.round(maxAlpha01 * 255f)));
        float softRatio = Math.max(0f, Math.min(1f, softnessPct / 100f));

        if (mode == PrivacyPrefs.MODE_SIDES) {
            float sideW = w * (sideWidthPct / 100f);
            drawHorizontalBand(canvas, w, h, sideW, rgb, maxA, softRatio, meshEnabled, density);
        } else if (mode == PrivacyPrefs.MODE_STRIP) {
            float bandH = h * (stripHeightPct / 100f);
            float centerY = h * (stripCenterPct / 100f);
            float topH = Math.max(0f, centerY - bandH / 2f);
            float bottomStart = Math.min(h, centerY + bandH / 2f);
            drawVerticalCurtains(canvas, w, h, topH, bottomStart, rgb, maxA, softRatio, meshEnabled, density);
        } else if (mode == PrivacyPrefs.MODE_VIGNETTE) {
            // 4-sided smooth elliptical + edge frame vignette
            float sideW = w * (sideWidthPct / 100f);
            drawHorizontalBand(canvas, w, h, sideW, rgb, maxA, Math.max(0.35f, softRatio), meshEnabled, density);

            float tbH = h * (sideWidthPct * 0.62f / 100f);
            drawVerticalCurtains(canvas, w, h, tbH, h - tbH, rgb, Math.round(maxA * 0.85f),
                    Math.max(0.45f, softRatio), false, density);

            float cx = w / 2f;
            float cy = h / 2f;
            float rx = Math.max(w, h) * (0.76f - sideWidthPct * 0.005f);
            Shader rad = new RadialGradient(
                cx, cy, Math.max(1f, rx),
                new int[] {
                    colorWithAlpha(rgb, 0),
                    colorWithAlpha(rgb, Math.round(maxA * 0.12f)),
                    colorWithAlpha(rgb, Math.round(maxA * 0.72f)),
                    colorWithAlpha(rgb, maxA)
                },
                new float[] { 0f, 0.42f, 0.76f, 1f },
                Shader.TileMode.CLAMP
            );
            paint.setShader(rad);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        } else if (mode == PrivacyPrefs.MODE_FULL) {
            // Base full-screen dim (about 42% of max opacity) so the whole screen is discreet
            int baseA = Math.round(maxA * 0.42f);
            paint.setShader(null);
            paint.setColor(colorWithAlpha(rgb, baseA));
            canvas.drawRect(0, 0, w, h, paint);

            // Stronger darkening on both sides on top of the dim base
            float sideW = w * ((sideWidthPct + 6) / 100f);
            int extraA = Math.min(255, Math.round(maxA * (isPreview ? 0.88f : 0.92f)));
            drawHorizontalBand(canvas, w, h, sideW, rgb, extraA, Math.max(0.4f, softRatio), meshEnabled, density);
        }
    }

    private void drawHorizontalBand(Canvas canvas, int w, int h, float sideW, int rgb,
                                    int maxA, float softRatio, boolean meshEnabled, float density) {
        if (sideW <= 1f) return;
        float solidStop = 1.0f - (0.95f * softRatio);
        if (solidStop < 0.02f) solidStop = 0.02f;

        int solid = colorWithAlpha(rgb, maxA);
        int mid = colorWithAlpha(rgb, Math.round(maxA * 0.62f));
        int clear = colorWithAlpha(rgb, 0);

        float[] stops;
        int[] colors;
        if (softRatio <= 0.02f) {
            stops = new float[] { 0f, 0.98f, 1f };
            colors = new int[] { solid, solid, clear };
        } else {
            float midStop = solidStop + (1f - solidStop) * 0.52f;
            stops = new float[] { 0f, solidStop, midStop, 1f };
            colors = new int[] { solid, solid, mid, clear };
        }

        // Left side curtain
        Shader leftShader = new LinearGradient(0, 0, sideW, 0, colors, stops, Shader.TileMode.CLAMP);
        paint.setShader(leftShader);
        canvas.drawRect(0, 0, sideW, h, paint);

        // Right side curtain
        Shader rightShader = new LinearGradient(w, 0, w - sideW, 0, colors, stops, Shader.TileMode.CLAMP);
        paint.setShader(rightShader);
        canvas.drawRect(w - sideW, 0, w, h, paint);
        paint.setShader(null);

        if (meshEnabled) {
            int step = Math.max(2, Math.round(3.0f * density));
            int meshA = Math.min(180, Math.round(maxA * 0.45f));
            ensureMesh(0x000000, step, meshA);
            float ext = sideW * Math.max(0.45f, solidStop + 0.14f);
            canvas.drawRect(0, 0, Math.min(w, ext), h, meshPaint);
            canvas.drawRect(Math.max(0, w - ext), 0, w, h, meshPaint);
        }
    }

    private void drawVerticalCurtains(Canvas canvas, int w, int h, float topH, float bottomStart,
                                      int rgb, int maxA, float softRatio, boolean meshEnabled, float density) {
        float solidStop = 1.0f - (0.95f * softRatio);
        if (solidStop < 0.02f) solidStop = 0.02f;

        int solid = colorWithAlpha(rgb, maxA);
        int mid = colorWithAlpha(rgb, Math.round(maxA * 0.62f));
        int clear = colorWithAlpha(rgb, 0);

        float[] stops;
        int[] colors;
        if (softRatio <= 0.02f) {
            stops = new float[] { 0f, 0.98f, 1f };
            colors = new int[] { solid, solid, clear };
        } else {
            float midStop = solidStop + (1f - solidStop) * 0.52f;
            stops = new float[] { 0f, solidStop, midStop, 1f };
            colors = new int[] { solid, solid, mid, clear };
        }

        if (topH > 1f) {
            Shader topShader = new LinearGradient(0, 0, 0, topH, colors, stops, Shader.TileMode.CLAMP);
            paint.setShader(topShader);
            canvas.drawRect(0, 0, w, topH, paint);
        }
        float botH = h - bottomStart;
        if (botH > 1f) {
            Shader botShader = new LinearGradient(0, h, 0, bottomStart, colors, stops, Shader.TileMode.CLAMP);
            paint.setShader(botShader);
            canvas.drawRect(0, bottomStart, w, h, paint);
        }
        paint.setShader(null);

        if (meshEnabled) {
            int step = Math.max(2, Math.round(3.0f * density));
            int meshA = Math.min(180, Math.round(maxA * 0.45f));
            ensureMesh(0x000000, step, meshA);
            if (topH > 1f) {
                float ext = topH * Math.max(0.45f, solidStop + 0.14f);
                canvas.drawRect(0, 0, w, Math.min(topH, ext), meshPaint);
            }
            if (botH > 1f) {
                float ext = botH * Math.max(0.45f, solidStop + 0.14f);
                canvas.drawRect(0, Math.max(bottomStart, h - ext), w, h, meshPaint);
            }
        }
    }
}
