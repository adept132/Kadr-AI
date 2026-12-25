// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.content.*;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.*;
import android.widget.Toast;

public final class QuickTile extends TileService {
    static ComponentName component(Context ctx) {
        return new ComponentName(ctx, QuickTile.class);
    }

    static void sync(Context ctx) {
        requestListeningState(ctx, component(ctx));
    }

    static void add(Activity activity) {add(activity,false);}
    static void add(Activity activity,boolean solve) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(android.app.StatusBarManager.class).requestAddTileService(
                solve?new ComponentName(activity,SolveTile.class):component(activity),
                solve?Words.solveTile():Words.kadrAi(), Icon.createWithResource(activity,solve?R.drawable.send_tile:R.drawable.mark),
                activity.getMainExecutor(), result -> {
                    String message = result == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                        ? Words.tileAdded() : result == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                        ? Words.tileAlreadyAdded() : solve?Words.solveTileHelp():Words.addKadrAiInQuickSettings();
                    Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                });
        } else {
            Toast.makeText(activity, solve?Words.solveTileHelp():Words.openQuickSettingsTapEditAnd(),
                Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(WatchService.running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(Words.kadrAi());
        if (Build.VERSION.SDK_INT >= 29) tile.setSubtitle(WatchService.running ? Words.stop() : Words.start());
        tile.updateTile();
    }

    @Override public void onClick() {
        super.onClick();
        if (WatchService.running) {
            stopService(new Intent(this, WatchService.class));
        } else if (isLocked()) {
            unlockAndRun(this::startSession);
        } else {
            startSession();
        }
    }

    static boolean ready(Context ctx) {
        Config config = new Config(ctx);
        boolean granted = false;
        for (UriPermission permission : ctx.getContentResolver().getPersistedUriPermissions()) {
            if (permission.isReadPermission() && permission.getUri().toString().equals(config.folder()))
                granted = true;
        }
        NotificationManager manager = WatchService.channels(ctx);
        return granted && (config.local() || config.configured()) && manager.areNotificationsEnabled()
                && manager.getNotificationChannel(WatchService.SESSION).getImportance() > 0
                && manager.getNotificationChannel(WatchService.ANSWERS).getImportance() > 0;
    }

    // The PendingIntent overload does not exist on API 28–33.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private void startSession() {
        if (WatchService.running) return;
        if (ready(this)) {
            try {
                startForegroundService(new Intent(this, WatchService.class));
                return;
            } catch (IllegalStateException ignored) { }
        }
        Intent launch = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE));
        } else {
            startActivityAndCollapse(launch);
        }
    }
}
