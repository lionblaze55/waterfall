/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Receives weather from the person's weather app (see {@link Weather}). Declared in the manifest
 * so weather apps find Waterfall in their list of apps to share with, and so it arrives even when
 * Waterfall isn't running.
 *
 * Any app can send this broadcast, so the message is treated as untrusted: it's size-limited and
 * checked, and at worst could show a wrong temperature. Parsing runs off the main thread because
 * the newer format is gzipped and can hold several locations.
 */
public final class WeatherReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        WaterfallApp app = WaterfallApp.self;
        if (app == null || !Weather.ACTION.equals(intent.getAction())) return;
        String sender = sender();
        PendingResult pending = goAsync();
        app.io.execute(() -> {
            try {
                long now = System.currentTimeMillis();
                Weather.Reading r = Weather.parse(intent, now);
                if (r != null) r = r.from(sender);
                // Written straight to storage, not with Prefs.put: new weather isn't a settings
                // change and mustn't rebuild the home screen. The home screen listens for the
                // reading's key and refreshes just the header.
                android.content.SharedPreferences.Editor ed = app.prefs.sp.edit();
                ed.putString(Prefs.WEATHER_SEEN, new Weather.Seen(now, r != null, sender).toJson());
                if (r != null) ed.putString(Prefs.WEATHER, r.toJson());
                ed.apply();
            } finally {
                pending.finish();
            }
        });
    }

    /**
     * The sending app's package, so tapping the weather opens it. Android 14+ reports it only when
     * the sender opts in (BroadcastOptions.setShareIdentityEnabled); otherwise "". Only valid
     * during onReceive.
     */
    private String sender() {
        if (Build.VERSION.SDK_INT < 34) return "";
        String pkg = getSentFromPackage();
        return pkg != null && pkg.matches("[A-Za-z0-9_.]{1,200}") ? pkg : "";
    }
}
