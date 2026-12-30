package com.privacy.curtain;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * Interactive mini smartphone screen showing sample Arabic chat + keyboard with the live privacy filter on top.
 */
public class PhonePreviewView extends View {
    public interface OnStripDragListener {
        void onStripCenterDragged(int centerPercent);
    }

    private final PrivacyRenderer renderer = new PrivacyRenderer();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frameRect = new RectF();
    private final RectF screenRect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path clipPath = new Path();
    private final float density;

    private int mode;
    private int tintRgb;
    private int opacityPct;
    private int sideWidthPct;
    private int stripHeightPct;
    private int stripCenterPct;
    private int softnessPct;
    private boolean meshEnabled;
    private boolean touchSafe;
    private OnStripDragListener stripDragListener;

    public PhonePreviewView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        textPaint.setTextAlign(Paint.Align.CENTER);
        refreshFromPrefs();
    }

    public void setOnStripDragListener(OnStripDragListener listener) {
        this.stripDragListener = listener;
    }

    public void refreshFromPrefs() {
        Context ctx = getContext();
        mode = PrivacyPrefs.getMode(ctx);
        tintRgb = PrivacyPrefs.getTintRgb(ctx);
        opacityPct = PrivacyPrefs.getOpacity(ctx);
        sideWidthPct = PrivacyPrefs.getSideWidth(ctx);
        stripHeightPct = PrivacyPrefs.getStripHeight(ctx);
        stripCenterPct = PrivacyPrefs.getStripCenter(ctx);
        softnessPct = PrivacyPrefs.getSoftness(ctx);
        meshEnabled = PrivacyPrefs.isMeshEnabled(ctx);
        touchSafe = PrivacyPrefs.isTouchSafe(ctx);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredW = Math.round(188 * density);
        int desiredH = Math.round(296 * density);
        int w = resolveSize(desiredW, widthMeasureSpec);
        int h = resolveSize(desiredH, heightMeasureSpec);
        setMeasuredDimension(w, h);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (mode != PrivacyPrefs.MODE_STRIP || screenRect.height() <= 0) {
            return super.onTouchEvent(event);
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            float rel = (event.getY() - screenRect.top) / screenRect.height();
            int pct = Math.max(12, Math.min(88, Math.round(rel * 100f)));
            stripCenterPct = pct;
            PrivacyPrefs.setStripCenter(getContext(), pct);
            invalidate();
            if (stripDragListener != null) {
                stripDragListener.onStripCenterDragged(pct);
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float pad = 4 * density;
        float bezel = 5.5f * density;

        float phoneW = Math.min(w - pad * 2, (h - pad * 2) * 0.56f);
        float phoneH = phoneW / 0.56f;
        float left = (w - phoneW) / 2f;
        float top = (h - phoneH) / 2f;

        frameRect.set(left, top, left + phoneW, top + phoneH);
        screenRect.set(left + bezel, top + bezel, left + phoneW - bezel, top + phoneH - bezel);
        float outerR = 24 * density;
        float innerR = 19 * density;

        // Soft glow behind phone mockup
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x336366F1);
        tmpRect.set(frameRect.left - 3 * density, frameRect.top - 2 * density,
                frameRect.right + 3 * density, frameRect.bottom + 5 * density);
        canvas.drawRoundRect(tmpRect, outerR + 3 * density, outerR + 3 * density, paint);

        // Phone body
        paint.setColor(0xFF0A0E1B);
        canvas.drawRoundRect(frameRect, outerR, outerR, paint);

        // Phone metallic rim
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(0xFF3E4E7A);
        canvas.drawRoundRect(frameRect, outerR, outerR, paint);
        paint.setStyle(Paint.Style.FILL);

        // Clip to inner screen
        clipPath.reset();
        clipPath.addRoundRect(screenRect, innerR, innerR, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);
        canvas.translate(screenRect.left, screenRect.top);

        int sw = Math.round(screenRect.width());
        int sh = Math.round(screenRect.height());

        drawMockPhoneContent(canvas, sw, sh);

        // Apply live privacy filter preview on top of mock chat + keyboard
        boolean coversCenter = (mode == PrivacyPrefs.MODE_VIGNETTE || mode == PrivacyPrefs.MODE_FULL);
        float raw = opacityPct / 100f;
        float effAlpha = (coversCenter || touchSafe) ? Math.min(raw, 0.79f) : Math.min(raw, 0.98f);
        renderer.drawFullOverlay(canvas, sw, sh, mode, tintRgb, sideWidthPct,
                stripHeightPct, stripCenterPct, softnessPct, meshEnabled, effAlpha, density * 0.6f, true);

        // Clear strip indicator guide inside preview when STRIP mode is selected
        if (mode == PrivacyPrefs.MODE_STRIP) {
            float bandH = sh * (stripHeightPct / 100f);
            float cy = sh * (stripCenterPct / 100f);
            float y1 = Math.max(2f, cy - bandH / 2f);
            float y2 = Math.min(sh - 2f, cy + bandH / 2f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * density);
            paint.setColor(0x9938BDF8);
            canvas.drawLine(0, y1, sw, y1, paint);
            canvas.drawLine(0, y2, sw, y2, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        // Camera punch-hole
        paint.setColor(0xFF05070E);
        canvas.drawCircle(sw / 2f, 9 * density, 3.2f * density, paint);

        canvas.restore();
    }

    private void drawMockPhoneContent(Canvas canvas, int sw, int sh) {
        // Light realistic chat background so darkening effect stands out vividly!
        paint.setColor(0xFFEAF0F7);
        canvas.drawRect(0, 0, sw, sh, paint);

        // Top app bar
        float topBarH = sh * 0.145f;
        paint.setColor(0xFFFFFFFF);
        canvas.drawRect(0, 0, sw, topBarH, paint);
        paint.setColor(0xFFD5DFEC);
        canvas.drawRect(0, topBarH - 1, sw, topBarH, paint);

        textPaint.setColor(0xFF1E293B);
        textPaint.setTextSize(8.5f * density);
        textPaint.setFakeBoldText(true);
        canvas.drawText("محادثة خاصة", sw / 2f, topBarH - 7 * density, textPaint);
        textPaint.setFakeBoldText(false);

        // Tiny status time
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(6.5f * density);
        textPaint.setColor(0xFF475569);
        canvas.drawText("9:41", 8 * density, 10 * density, textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);

        // Chat bubbles (showing text spanning across the edges so user sees what gets hidden!)
        float y = topBarH + 9 * density;
        drawBubble(canvas, sw * 0.06f, y, sw * 0.72f, 21 * density, 0xFFFFFFFF, 0xFF1E293B, "بعتلك الرقم السري في رسالة");
        y += 27 * density;
        drawBubble(canvas, sw * 0.22f, y, sw * 0.72f, 21 * density, 0xFF4F46E5, 0xFFFFFFFF, "تمام وصل، هشوفه لوحدي");
        y += 27 * density;
        drawBubble(canvas, sw * 0.06f, y, sw * 0.78f, 21 * density, 0xFFFFFFFF, 0xFF1E293B, "الجناب بتضلم واللي جنبك مش");
        y += 27 * density;
        drawBubble(canvas, sw * 0.16f, y, sw * 0.78f, 21 * density, 0xFF10B981, 0xFFFFFFFF, "شايف الكلام أو الكيبورد");

        // Input field
        float kbH = sh * 0.31f;
        float inputH = 19 * density;
        float inputTop = sh - kbH - inputH - 4 * density;
        paint.setColor(0xFFFFFFFF);
        tmpRect.set(6 * density, inputTop, sw - 6 * density, inputTop + inputH);
        canvas.drawRoundRect(tmpRect, 9 * density, 9 * density, paint);
        textPaint.setColor(0xFF64748B);
        textPaint.setTextSize(6.8f * density);
        canvas.drawText("اكتب رسالتك...", sw * 0.56f, inputTop + 12.2f * density, textPaint);

        // Mini keyboard background
        float kbTop = sh - kbH;
        paint.setColor(0xFFD5DCE6);
        canvas.drawRect(0, kbTop, sw, sh, paint);

        // 4 keyboard rows
        int rows = 4;
        float rowGap = 3 * density;
        float keyGap = 2.2f * density;
        float rowH = (kbH - rowGap * (rows + 1) - 6 * density) / rows;
        int[] colsPerRow = new int[] { 10, 9, 7, 1 };
        for (int r = 0; r < rows; r++) {
            float ry = kbTop + rowGap + r * (rowH + rowGap);
            int cols = colsPerRow[r];
            float padX = (r == 2) ? 14 * density : (r == 3 ? 28 * density : 4 * density);
            float availW = sw - padX * 2 - keyGap * (cols - 1);
            float kw = availW / cols;
            paint.setColor(r == 3 ? 0xFFEEF2F7 : 0xFFFFFFFF);
            for (int c = 0; c < cols; c++) {
                float kx = padX + c * (kw + keyGap);
                tmpRect.set(kx, ry, kx + kw, ry + rowH);
                canvas.drawRoundRect(tmpRect, 2.5f * density, 2.5f * density, paint);
            }
        }
    }

    private void drawBubble(Canvas canvas, float x, float y, float w, float h,
                            int bgColor, int fgColor, String text) {
        paint.setColor(bgColor);
        tmpRect.set(x, y, x + w, y + h);
        canvas.drawRoundRect(tmpRect, 8 * density, 8 * density, paint);
        textPaint.setColor(fgColor);
        textPaint.setTextSize(6.4f * density);
        canvas.drawText(text, x + w / 2f, y + h / 2f + 2.3f * density, textPaint);
    }
}
