// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public final class KadrWidget extends AppWidgetProvider {
    static void sync(Context c) {
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        ComponentName name=new ComponentName(c,KadrWidget.class);
        if (manager==null || manager.getAppWidgetIds(name).length==0) return;
        RemoteViews view=new RemoteViews(c.getPackageName(),R.layout.kadr_widget);
        view.setTextViewText(R.id.widgetHome,Words.kadrAi());
        view.setTextViewText(R.id.widgetToggle,WatchService.running ? Words.stop() : Words.start());
        view.setOnClickPendingIntent(R.id.widgetToggle,PendingIntent.getBroadcast(c,0,
            new Intent(c,KadrWidget.class).setAction("app.kadrai.TOGGLE"),PendingIntent.FLAG_IMMUTABLE));
        view.setOnClickPendingIntent(R.id.widgetHome,PendingIntent.getActivity(c,0,
            new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(name,view);
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids) { sync(c); }
    @Override public void onReceive(Context c,Intent i) {
        super.onReceive(c,i);
        if (!"app.kadrai.TOGGLE".equals(i.getAction())) return;
        Intent service=new Intent(c,WatchService.class);
        if (WatchService.running) c.stopService(service);
        else if (!c.getSystemService(KeyguardManager.class).isDeviceLocked() && QuickTile.ready(c)) {
            try { c.startForegroundService(service); }
            catch (RuntimeException e) { open(c); }
        } else open(c);
    }
    private void open(Context c) {
        c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
