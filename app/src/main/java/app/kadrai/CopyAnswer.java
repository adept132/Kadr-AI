// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.*;
import android.os.*;
import android.widget.Toast;

public final class CopyAnswer extends BroadcastReceiver {
    static void copy(Context c,String value) {
        ClipData clip=ClipData.newPlainText(Words.kadrAi(),value);
        PersistableBundle extras=new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(extras);
        c.getSystemService(ClipboardManager.class).setPrimaryClip(clip);
        if (Build.VERSION.SDK_INT<33) Toast.makeText(c,Words.answerCopied(),Toast.LENGTH_SHORT).show();
    }

    @Override public void onReceive(Context c,Intent intent) {
        long id=intent.getLongExtra("id",-1);
        if (id<=0 || c.getSystemService(android.app.KeyguardManager.class).isDeviceLocked()) return;
        PendingResult result=goAsync();
        new Thread(()->{
            try {
                String value=History.get(c).read(id).get(0).getString("answer");
                new Handler(Looper.getMainLooper()).post(()->copy(c,value));
            } catch (Exception ignored) {
                new Handler(Looper.getMainLooper()).post(()->Toast.makeText(c,Words.entryUnavailable(),Toast.LENGTH_SHORT).show());
            } finally { result.finish(); }
        }).start();
    }
}
