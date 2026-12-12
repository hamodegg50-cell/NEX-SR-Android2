package com.nex.sr;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class QuickTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(FloatingService.isRecActive ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            tile.setLabel(FloatingService.isRecActive ? "إيقاف التسجيل" : "NEX SR");
            tile.updateTile();
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        if (FloatingService.isRecActive) {
            Intent stopIntent = new Intent(this, FloatingService.class);
            stopIntent.setAction("STOP_REC");
            startService(stopIntent);
            Tile tile = getQsTile();
            if (tile != null) { tile.setState(Tile.STATE_INACTIVE); tile.setLabel("NEX SR"); tile.updateTile(); }
        } else {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pi = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(i);
            }
        }
    }
}
