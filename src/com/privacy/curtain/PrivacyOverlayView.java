package com.privacy.curtain;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

public class PrivacyOverlayView extends View {
    private final PrivacyRenderer renderer = new PrivacyRenderer();
    private final int role;

    private int mode;
    private int tintRgb;
    private int sideWidthPct;
    private int stripHeightPct;
    private int stripCenterPct;
    private int softnessPct;
    private boolean meshEnabled;
    private float density;

    public PrivacyOverlayView(Context context, int role) {
        super(context);
        this.role = role;
        this.density = context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setFocusable(false);
        setClickable(false);
        refreshFromPrefs();
    }

    public void refreshFromPrefs() {
        Context ctx = getContext();
        this.mode = PrivacyPrefs.getMode(ctx);
        this.tintRgb = PrivacyPrefs.getTintRgb(ctx);
        this.sideWidthPct = PrivacyPrefs.getSideWidth(ctx);
        this.stripHeightPct = PrivacyPrefs.getStripHeight(ctx);
        this.stripCenterPct = PrivacyPrefs.getStripCenter(ctx);
        this.softnessPct = PrivacyPrefs.getSoftness(ctx);
        this.meshEnabled = PrivacyPrefs.isMeshEnabled(ctx);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (role == PrivacyRenderer.ROLE_FULL_WINDOW) {
            // WindowManager.LayoutParams.alpha controls global opacity on API 31+ InputDispatcher,
            // so draw with maxAlpha01 = 1.0f inside the window surface.
            renderer.drawFullOverlay(canvas, w, h, mode, tintRgb, sideWidthPct,
                    stripHeightPct, stripCenterPct, softnessPct, meshEnabled,
                    1.0f, density, false);
        } else {
            renderer.drawEdgeWindow(canvas, w, h, role, tintRgb, softnessPct, meshEnabled, density);
        }
    }
}
