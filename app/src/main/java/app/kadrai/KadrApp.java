// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.Application;
import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

/** Initializes localized strings even when a tile, service or widget starts the process. */
public final class KadrApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        select(this);
    }

    static int choice(Context context) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList languages = context.getSystemService(LocaleManager.class).getApplicationLocales();
            if (languages.isEmpty()) return Words.SYSTEM;
            return "ru".equals(languages.get(0).getLanguage()) ? Words.RUSSIAN : Words.ENGLISH;
        }
        return Words.choice(context.getSharedPreferences("settings", MODE_PRIVATE).getInt("uiLanguage", Words.SYSTEM));
    }

    static void select(Context context) {
        Context app = context.getApplicationContext();
        Words.select(choice(app), app.getResources().getConfiguration().getLocales().get(0));
    }

    static void applyLanguage(Context context, int choice) {
        Context app = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleList languages = choice == Words.SYSTEM ? LocaleList.getEmptyLocaleList()
                : LocaleList.forLanguageTags(choice == Words.RUSSIAN ? "ru" : "en");
            app.getSystemService(LocaleManager.class).setApplicationLocales(languages);
        } else {
            app.getSharedPreferences("settings", MODE_PRIVATE).edit().putInt("uiLanguage", choice).apply();
        }
        select(app);
        KadrWidget.sync(app);
        QuickTile.sync(app);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        select(this);
        KadrWidget.sync(this);
        QuickTile.sync(this);
    }
}
