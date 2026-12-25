// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.ComponentName;
import android.content.Context;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** A separate momentary action. Never start a monitor or send a later batch. */
public final class SolveTile extends TileService {
    private int shown;
    static void sync(Context c){
        requestListeningState(c,new ComponentName(c,SolveTile.class));
    }
    @Override public void onStartListening(){
        super.onStartListening();
        Tile tile=getQsTile();
        if(tile==null)return;
        shown=WatchService.pendingToken();
        tile.setLabel(Words.solveTile());
        tile.setState(shown==0?Tile.STATE_UNAVAILABLE:Tile.STATE_ACTIVE);
        tile.updateTile();
    }
    @Override public void onClick(){
        super.onClick();
        final int token=shown;
        if(token==0)return;
        if(isLocked())unlockAndRun(()->WatchService.solveFromTile(token));
        else WatchService.solveFromTile(token);
    }
}
