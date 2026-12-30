package com.privacy.curtain;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.service.quicksettings.TileService;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

public class PrivacyService extends Service {
    public static final String ACTION_START = "com.privacy.curtain.START";
    public static final String ACTION_UPDATE = "com.privacy.curtain.UPDATE";
    public static final String ACTION_PAUSE = "com.privacy.curtain.PAUSE";
    public static final String ACTION_RESUME = "com.privacy.curtain.RESUME";
    public static final String ACTION_TOGGLE_PAUSE = "com.privacy.curtain.TOGGLE_PAUSE";
    public static final String ACTION_CYCLE_MODE = "com.privacy.curtain.CYCLE_MODE";
    public static final String ACTION_STOP = "com.privacy.curtain.STOP";

    private static final String CHANNEL_ID = "privacy_curtain_channel";
    private static final int NOTIF_ID = 1001;

    public interface StateListener {
        void onStateChanged();
    }

    private static StateListener stateListener;
    private static PrivacyService activeInstance;

    public static void setStateListener(StateListener listener) {
        stateListener = listener;
    }

    /**
     * Fast in-process refresh for smooth slider dragging without spamming startForegroundService().
     */
    public static boolean refreshActiveInstance() {
        PrivacyService svc = activeInstance;
        if (svc == null || !PrivacyPrefs.isRunning(svc) || !Settings.canDrawOverlays(svc)) {
            return false;
        }
        svc.syncAllViews();
        return true;
    }

    private static void emitStateChanged(Context ctx) {
        if (stateListener != null) {
            stateListener.onStateChanged();
        }
        try {
            TileService.requestListeningState(ctx, new ComponentName(ctx, PrivacyTileService.class));
        } catch (Throwable ignored) {
        }
    }

    public static void sendAction(Context ctx, String action) {
        Intent i = new Intent(ctx, PrivacyService.class);
        i.setAction(action);
        if (ACTION_STOP.equals(action) && !PrivacyPrefs.isRunning(ctx)) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.startForegroundService(i);
        } else {
            ctx.startService(i);
        }
    }

    private WindowManager wm;
    private PrivacyOverlayView leftView;
    private PrivacyOverlayView rightView;
    private PrivacyOverlayView topView;
    private PrivacyOverlayView bottomView;
    private PrivacyOverlayView fullView;
    private View stripHandleView;
    private ImageView bubbleView;

    private WindowManager.LayoutParams leftParams;
    private WindowManager.LayoutParams rightParams;
    private WindowManager.LayoutParams topParams;
    private WindowManager.LayoutParams bottomParams;
    private WindowManager.LayoutParams fullParams;
    private WindowManager.LayoutParams stripHandleParams;
    private WindowManager.LayoutParams bubbleParams;

    private int activeMode = -1;
    private boolean isForegroundStarted = false;

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = (intent != null && intent.getAction() != null) ? intent.getAction() : ACTION_START;

        // Always satisfy startForeground contract first
        if (!isForegroundStarted) {
            startAsForeground();
        }

        if (ACTION_STOP.equals(action)) {
            PrivacyPrefs.setRunning(this, false);
            PrivacyPrefs.setPaused(this, false);
            removeAllOverlays();
            removeBubble();
            emitStateChanged(this);
            stopForeground(true);
            isForegroundStarted = false;
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!Settings.canDrawOverlays(this)) {
            PrivacyPrefs.setRunning(this, false);
            PrivacyPrefs.setPaused(this, false);
            removeAllOverlays();
            removeBubble();
            emitStateChanged(this);
            stopForeground(true);
            isForegroundStarted = false;
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action)) {
            PrivacyPrefs.setRunning(this, true);
            PrivacyPrefs.setPaused(this, false);
        } else if (ACTION_PAUSE.equals(action)) {
            PrivacyPrefs.setRunning(this, true);
            PrivacyPrefs.setPaused(this, true);
        } else if (ACTION_RESUME.equals(action)) {
            PrivacyPrefs.setRunning(this, true);
            PrivacyPrefs.setPaused(this, false);
        } else if (ACTION_TOGGLE_PAUSE.equals(action)) {
            PrivacyPrefs.setRunning(this, true);
            PrivacyPrefs.setPaused(this, !PrivacyPrefs.isPaused(this));
        } else if (ACTION_CYCLE_MODE.equals(action)) {
            int nextMode = (PrivacyPrefs.getMode(this) + 1) % 4;
            PrivacyPrefs.setMode(this, nextMode);
            PrivacyPrefs.setRunning(this, true);
            PrivacyPrefs.setPaused(this, false);
        } else if (ACTION_UPDATE.equals(action)) {
            if (!PrivacyPrefs.isRunning(this)) {
                stopForeground(true);
                isForegroundStarted = false;
                stopSelf();
                return START_NOT_STICKY;
            }
        }

        syncAllViews();
        updateNotification();
        emitStateChanged(this);
        return START_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (PrivacyPrefs.isRunning(this)) {
            syncAllViews();
        }
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        removeAllOverlays();
        removeBubble();
        if (PrivacyPrefs.isRunning(this)) {
            PrivacyPrefs.setRunning(this, false);
            PrivacyPrefs.setPaused(this, false);
            emitStateChanged(this);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startAsForeground() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notification);
        }
        isForegroundStarted = true;
    }

    private void createNotificationChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
        );
        ch.setDescription(getString(R.string.notif_channel_desc));
        ch.setShowBadge(false);
        ch.enableVibration(false);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildNotification());
        }
    }

    private Notification buildNotification() {
        boolean paused = PrivacyPrefs.isPaused(this);
        int mode = PrivacyPrefs.getMode(this);
        String modeLabel = PrivacyPrefs.MODE_NAMES[mode];

        String title = paused ? getString(R.string.notif_title_paused) : getString(R.string.notif_title_active);
        String content = paused
                ? "اضغط «إظهار» لتفعيل التعتيم مرة أخرى"
                : modeLabel + " • شدة التعتيم " + PrivacyPrefs.getOpacity(this) + "%";

        PendingIntent openApp = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );

        PendingIntent togglePi = servicePendingIntent(1, paused ? ACTION_RESUME : ACTION_PAUSE);
        PendingIntent modePi = servicePendingIntent(2, ACTION_CYCLE_MODE);
        PendingIntent stopPi = servicePendingIntent(3, ACTION_STOP);

        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(title)
                .setContentText(content)
                .setContentIntent(openApp)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setColor(0xFF6366F1)
                .addAction(new Notification.Action.Builder(
                        null,
                        getString(paused ? R.string.notif_action_resume : R.string.notif_action_pause),
                        togglePi).build())
                .addAction(new Notification.Action.Builder(
                        null,
                        getString(R.string.notif_action_mode),
                        modePi).build())
                .addAction(new Notification.Action.Builder(
                        null,
                        getString(R.string.notif_action_stop),
                        stopPi).build());

        return b.build();
    }

    private PendingIntent servicePendingIntent(int reqCode, String action) {
        Intent i = new Intent(this, PrivacyService.class);
        i.setAction(action);
        return PendingIntent.getService(
                this, reqCode, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
    }

    private Point getScreenSize() {
        Point p = new Point();
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Rect bounds = wm.getMaximumWindowMetrics().getBounds();
            p.x = bounds.width();
            p.y = bounds.height();
        } else {
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            p.x = dm.widthPixels;
            p.y = dm.heightPixels;
        }
        return p;
    }

    private WindowManager.LayoutParams createOverlayParams(int w, int h, int x, int y, float alpha) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                w, h, x, y,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.alpha = alpha;
        if (Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return lp;
    }

    private void syncAllViews() {
        boolean paused = PrivacyPrefs.isPaused(this);
        if (paused) {
            removeAllOverlays();
        } else {
            int mode = PrivacyPrefs.getMode(this);
            if (activeMode != mode) {
                removeAllOverlays();
                activeMode = mode;
            }
            applyModeOverlays(mode);
        }

        if (PrivacyPrefs.isShowBubble(this)) {
            showOrUpdateBubble();
        } else {
            removeBubble();
        }
    }

    private void applyModeOverlays(int mode) {
        Point size = getScreenSize();
        int screenW = size.x;
        int screenH = size.y;

        if (mode == PrivacyPrefs.MODE_SIDES) {
            float alpha = PrivacyPrefs.getEffectiveOpacity(this, false);
            int sideW = Math.max(24, Math.round(screenW * (PrivacyPrefs.getSideWidth(this) / 100f)));

            if (leftView == null) {
                leftView = new PrivacyOverlayView(this, PrivacyRenderer.ROLE_LEFT_EDGE);
                leftParams = createOverlayParams(sideW, screenH, 0, 0, alpha);
                wm.addView(leftView, leftParams);
            } else {
                leftParams.width = sideW;
                leftParams.height = screenH;
                leftParams.x = 0;
                leftParams.y = 0;
                leftParams.alpha = alpha;
                wm.updateViewLayout(leftView, leftParams);
                leftView.refreshFromPrefs();
            }

            if (rightView == null) {
                rightView = new PrivacyOverlayView(this, PrivacyRenderer.ROLE_RIGHT_EDGE);
                rightParams = createOverlayParams(sideW, screenH, screenW - sideW, 0, alpha);
                wm.addView(rightView, rightParams);
            } else {
                rightParams.width = sideW;
                rightParams.height = screenH;
                rightParams.x = screenW - sideW;
                rightParams.y = 0;
                rightParams.alpha = alpha;
                wm.updateViewLayout(rightView, rightParams);
                rightView.refreshFromPrefs();
            }
        } else if (mode == PrivacyPrefs.MODE_STRIP) {
            float alpha = PrivacyPrefs.getEffectiveOpacity(this, false);
            int bandH = Math.max(40, Math.round(screenH * (PrivacyPrefs.getStripHeight(this) / 100f)));
            int centerY = Math.round(screenH * (PrivacyPrefs.getStripCenter(this) / 100f));
            int topH = Math.max(0, Math.min(screenH - bandH, centerY - bandH / 2));
            int bottomY = Math.min(screenH, topH + bandH);
            int bottomH = Math.max(0, screenH - bottomY);

            if (topView == null) {
                topView = new PrivacyOverlayView(this, PrivacyRenderer.ROLE_TOP_EDGE);
                topParams = createOverlayParams(screenW, Math.max(1, topH), 0, 0, alpha);
                wm.addView(topView, topParams);
            } else {
                topParams.width = screenW;
                topParams.height = Math.max(1, topH);
                topParams.x = 0;
                topParams.y = 0;
                topParams.alpha = alpha;
                topView.setVisibility(topH > 2 ? View.VISIBLE : View.INVISIBLE);
                wm.updateViewLayout(topView, topParams);
                topView.refreshFromPrefs();
            }

            if (bottomView == null) {
                bottomView = new PrivacyOverlayView(this, PrivacyRenderer.ROLE_BOTTOM_EDGE);
                bottomParams = createOverlayParams(screenW, Math.max(1, bottomH), 0, bottomY, alpha);
                wm.addView(bottomView, bottomParams);
            } else {
                bottomParams.width = screenW;
                bottomParams.height = Math.max(1, bottomH);
                bottomParams.x = 0;
                bottomParams.y = bottomY;
                bottomParams.alpha = alpha;
                bottomView.setVisibility(bottomH > 2 ? View.VISIBLE : View.INVISIBLE);
                wm.updateViewLayout(bottomView, bottomParams);
                bottomView.refreshFromPrefs();
            }

            showOrUpdateStripHandle(screenW, screenH, topH + bandH / 2);
        } else {
            // MODE_VIGNETTE or MODE_FULL — covers center, so strictly cap alpha at 0.79f for touch pass-through
            float alpha = PrivacyPrefs.getEffectiveOpacity(this, true);
            if (fullView == null) {
                fullView = new PrivacyOverlayView(this, PrivacyRenderer.ROLE_FULL_WINDOW);
                fullParams = createOverlayParams(screenW, screenH, 0, 0, alpha);
                wm.addView(fullView, fullParams);
            } else {
                fullParams.width = screenW;
                fullParams.height = screenH;
                fullParams.x = 0;
                fullParams.y = 0;
                fullParams.alpha = alpha;
                wm.updateViewLayout(fullView, fullParams);
                fullView.refreshFromPrefs();
            }
        }
    }

    private void showOrUpdateStripHandle(int screenW, int screenH, int centerY) {
        float d = getResources().getDisplayMetrics().density;
        int hw = Math.round(28 * d);
        int hh = Math.round(58 * d);
        int hx = screenW - hw - Math.round(4 * d);
        int hy = Math.max(Math.round(32 * d), Math.min(screenH - hh - Math.round(32 * d), centerY - hh / 2));

        if (stripHandleView == null) {
            TextView tv = new TextView(this);
            tv.setText("⋮\n⋮");
            tv.setTextColor(0xEEFFFFFF);
            tv.setTextSize(10f);
            tv.setGravity(Gravity.CENTER);
            tv.setLineSpacing(0f, 0.7f);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xBB4F46E5);
            bg.setCornerRadius(14 * d);
            bg.setStroke(Math.round(1.2f * d), 0xAAE0E7FF);
            tv.setBackground(bg);

            stripHandleParams = new WindowManager.LayoutParams(
                    hw, hh, hx, hy,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
            );
            stripHandleParams.gravity = Gravity.TOP | Gravity.LEFT;
            tv.setOnTouchListener(new View.OnTouchListener() {
                float startRawY;
                int startY;

                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    Point sz = getScreenSize();
                    switch (e.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            startRawY = e.getRawY();
                            startY = stripHandleParams.y;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            int newY = startY + Math.round(e.getRawY() - startRawY);
                            int minY = Math.round(24 * d);
                            int maxY = sz.y - hh - Math.round(24 * d);
                            newY = Math.max(minY, Math.min(maxY, newY));
                            stripHandleParams.y = newY;
                            wm.updateViewLayout(stripHandleView, stripHandleParams);
                            int pct = Math.round(((newY + hh / 2f) / sz.y) * 100f);
                            PrivacyPrefs.setStripCenter(PrivacyService.this, pct);
                            repositionStripCurtains(sz.x, sz.y, pct);
                            return true;
                        case MotionEvent.ACTION_UP:
                            emitStateChanged(PrivacyService.this);
                            return true;
                    }
                    return false;
                }
            });
            stripHandleView = tv;
            wm.addView(stripHandleView, stripHandleParams);
        } else {
            stripHandleParams.x = hx;
            stripHandleParams.y = hy;
            wm.updateViewLayout(stripHandleView, stripHandleParams);
        }
    }

    private void repositionStripCurtains(int screenW, int screenH, int centerPct) {
        if (topView == null || bottomView == null) return;
        int bandH = Math.max(40, Math.round(screenH * (PrivacyPrefs.getStripHeight(this) / 100f)));
        int centerY = Math.round(screenH * (centerPct / 100f));
        int topH = Math.max(0, Math.min(screenH - bandH, centerY - bandH / 2));
        int bottomY = Math.min(screenH, topH + bandH);
        int bottomH = Math.max(0, screenH - bottomY);

        topParams.height = Math.max(1, topH);
        topView.setVisibility(topH > 2 ? View.VISIBLE : View.INVISIBLE);
        wm.updateViewLayout(topView, topParams);

        bottomParams.y = bottomY;
        bottomParams.height = Math.max(1, bottomH);
        bottomView.setVisibility(bottomH > 2 ? View.VISIBLE : View.INVISIBLE);
        wm.updateViewLayout(bottomView, bottomParams);
    }

    private void showOrUpdateBubble() {
        float d = getResources().getDisplayMetrics().density;
        int sizePx = Math.round(44 * d);
        boolean paused = PrivacyPrefs.isPaused(this);
        Point sz = getScreenSize();
        boolean onRight = PrivacyPrefs.isBubbleOnRight(this);
        int bx = onRight ? (sz.x - sizePx - Math.round(8 * d)) : Math.round(8 * d);
        int by = Math.round(sz.y * (PrivacyPrefs.getBubbleYPercent(this) / 100f)) - sizePx / 2;
        by = Math.max(Math.round(36 * d), Math.min(sz.y - sizePx - Math.round(48 * d), by));

        if (bubbleView == null) {
            bubbleView = new ImageView(this);
            int pad = Math.round(10 * d);
            bubbleView.setPadding(pad, pad, pad, pad);
            bubbleView.setImageResource(R.drawable.ic_shield);
            bubbleView.setElevation(8 * d);

            bubbleParams = new WindowManager.LayoutParams(
                    sizePx, sizePx, bx, by,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            bubbleParams.gravity = Gravity.TOP | Gravity.LEFT;

            bubbleView.setOnTouchListener(new View.OnTouchListener() {
                float downRawX, downRawY;
                int startX, startY;
                boolean dragged;
                long downTime;

                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    Point screen = getScreenSize();
                    switch (e.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            downRawX = e.getRawX();
                            downRawY = e.getRawY();
                            startX = bubbleParams.x;
                            startY = bubbleParams.y;
                            dragged = false;
                            downTime = System.currentTimeMillis();
                            v.setAlpha(0.95f);
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            int dx = Math.round(e.getRawX() - downRawX);
                            int dy = Math.round(e.getRawY() - downRawY);
                            if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                                dragged = true;
                            }
                            if (dragged) {
                                bubbleParams.x = Math.max(0, Math.min(screen.x - sizePx, startX + dx));
                                bubbleParams.y = Math.max(Math.round(28 * d), Math.min(screen.y - sizePx - Math.round(28 * d), startY + dy));
                                wm.updateViewLayout(bubbleView, bubbleParams);
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (!dragged && System.currentTimeMillis() - downTime < 450) {
                                // Quick tap toggles pause/resume
                                boolean nowPaused = !PrivacyPrefs.isPaused(PrivacyService.this);
                                PrivacyPrefs.setPaused(PrivacyService.this, nowPaused);
                                syncAllViews();
                                updateNotification();
                                emitStateChanged(PrivacyService.this);
                            } else {
                                boolean snapRight = (bubbleParams.x + sizePx / 2) >= (screen.x / 2);
                                bubbleParams.x = snapRight ? (screen.x - sizePx - Math.round(8 * d)) : Math.round(8 * d);
                                wm.updateViewLayout(bubbleView, bubbleParams);
                                PrivacyPrefs.setBubbleOnRight(PrivacyService.this, snapRight);
                                int yPct = Math.round(((bubbleParams.y + sizePx / 2f) / screen.y) * 100f);
                                PrivacyPrefs.setBubbleYPercent(PrivacyService.this, yPct);
                            }
                            v.setAlpha(PrivacyPrefs.isPaused(PrivacyService.this) ? 0.58f : 0.72f);
                            return true;
                    }
                    return false;
                }
            });

            styleBubble(bubbleView, paused, d);
            wm.addView(bubbleView, bubbleParams);
        } else {
            styleBubble(bubbleView, paused, d);
            bubbleParams.x = bx;
            bubbleParams.y = by;
            wm.updateViewLayout(bubbleView, bubbleParams);
        }
    }

    private void styleBubble(ImageView view, boolean paused, float d) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(paused ? 0xCC334155 : 0xCC4F46E5);
        bg.setStroke(Math.round(1.5f * d), paused ? 0x8894A3B8 : 0xCCE0E7FF);
        view.setBackground(bg);
        view.setColorFilter(paused ? Color.parseColor("#CBD5E1") : Color.WHITE);
        view.setAlpha(paused ? 0.58f : 0.72f);
    }

    private void safeRemove(View v) {
        if (v != null) {
            try {
                wm.removeView(v);
            } catch (Throwable ignored) {
            }
        }
    }

    private void removeAllOverlays() {
        safeRemove(leftView);
        safeRemove(rightView);
        safeRemove(topView);
        safeRemove(bottomView);
        safeRemove(fullView);
        safeRemove(stripHandleView);
        leftView = null;
        rightView = null;
        topView = null;
        bottomView = null;
        fullView = null;
        stripHandleView = null;
        activeMode = -1;
    }

    private void removeBubble() {
        safeRemove(bubbleView);
        bubbleView = null;
    }
}
