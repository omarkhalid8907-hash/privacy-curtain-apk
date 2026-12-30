package com.privacy.curtain;

import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class PrivacyTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileState();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (!Settings.canDrawOverlays(this)) {
            Intent openApp = new Intent(this, MainActivity.class);
            openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(android.app.PendingIntent.getActivity(
                        this, 0, openApp,
                        android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT));
            } else {
                startActivityAndCollapse(openApp);
            }
            return;
        }

        boolean running = PrivacyPrefs.isRunning(this);
        boolean paused = PrivacyPrefs.isPaused(this);

        if (!running) {
            Intent i = new Intent(this, PrivacyService.class);
            i.setAction(PrivacyService.ACTION_START);
            startForegroundService(i);
        } else {
            Intent i = new Intent(this, PrivacyService.class);
            i.setAction(paused ? PrivacyService.ACTION_RESUME : PrivacyService.ACTION_PAUSE);
            startForegroundService(i);
        }

        updateTileState();
    }

    private void updateTileState() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean running = PrivacyPrefs.isRunning(this);
        boolean paused = PrivacyPrefs.isPaused(this);
        if (running && !paused) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setLabel("الخصوصية: شغال");
        } else if (running && paused) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel("الخصوصية: مخفي");
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel("ستار الخصوصية");
        }
        tile.updateTile();
    }
}
