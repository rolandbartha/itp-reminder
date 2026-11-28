package net.rolibrt.itp_notifier;

import android.app.Application;

/** Applies the display settings once, when the app starts. */
public class ItpNotifierApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        DisplaySettings.applyTheme(this);
    }
}
