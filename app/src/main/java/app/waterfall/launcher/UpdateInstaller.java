/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;

/**
 * Downloads an update and hands it to Android's installer, for the popup in {@link Updates}.
 *
 * <p>{@link #start} shows a progress bar while the APK is written straight into an install
 * session, so there is no file to clean up. Android then reports to this receiver, which opens
 * the system's "update this app?" screen. The first time, Android also asks to allow Waterfall to
 * install apps. Android refuses an APK that isn't Waterfall or isn't signed with the same key as
 * the installed copy, so a bad download can't replace it.
 */
public final class UpdateInstaller extends BroadcastReceiver {
    /** One download. The background thread stops when {@link #cancelled} is set. */
    private static final class Download {
        volatile boolean cancelled;
    }

    /** Downloads {@code release} with a progress bar, then opens Android's installer. */
    static void start(final Activity activity, final Updates.Release release) {
        final WaterfallApp app = (WaterfallApp) activity.getApplication();
        final Download download = new Download();
        final ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        int pad = Ui.dp(activity, 24);
        bar.setPadding(pad, pad, pad, 0);
        bar.setMax(100);
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Downloading Waterfall " + release.version)
                .setView(bar)
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        download.cancelled = true;
                    }
                })
                .show();

        WaterfallApp.background("waterfall-update").newThread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    install(app, release, download, bar);
                    ok = true;
                } catch (Exception ignored) {
                    // reported below
                }
                final boolean failed = !ok && !download.cancelled;
                app.main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.isDestroyed()) return; // its dialogs went with it
                        dialog.dismiss();
                        if (failed && !activity.isFinishing()) offerBrowser(activity, release);
                    }
                });
            }
        }).start();
    }

    /** Downloads the APK into a new install session and commits it. Blocks. */
    private static void install(Context c, Updates.Release release, Download download, ProgressBar bar)
            throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName()); // refuse anything that isn't Waterfall
        int id = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(id);
        boolean committed = false;
        try {
            copy(release, session, download, bar);
            // Android fills in the result, so from Android 12 the intent must be marked mutable
            // (PendingIntent.FLAG_MUTABLE). It is explicit, so only this receiver can get it.
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 1 << 25 : 0);
            Intent result = new Intent(c, UpdateInstaller.class);
            session.commit(PendingIntent.getBroadcast(c, id, result, flags).getIntentSender());
            committed = true;
        } finally {
            if (!committed) session.abandon();
            session.close();
        }
    }

    /** Copies the APK from GitHub into the session, moving the progress bar. */
    private static void copy(Updates.Release release, PackageInstaller.Session session, Download download,
                             ProgressBar bar) throws IOException {
        HttpURLConnection conn = Updates.connect(release.apk);
        try {
            long total = conn.getContentLength(), done = 0;
            try (InputStream in = conn.getInputStream();
                    OutputStream out = session.openWrite("waterfall.apk", 0, total)) {
                byte[] buf = new byte[64 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    if (download.cancelled) throw new IOException("cancelled");
                    out.write(buf, 0, n);
                    done += n;
                    if (total > 0) bar.setProgress((int) (done * 100 / total)); // safe from any thread
                }
                session.fsync(out);
            }
            if (download.cancelled || (total > 0 && done != total)) throw new IOException("incomplete");
        } finally {
            conn.disconnect();
        }
    }

    /** After a failed download: offers the release page instead. */
    private static void offerBrowser(final Activity activity, final Updates.Release release) {
        new AlertDialog.Builder(activity)
                .setTitle("Updates")
                .setMessage("Couldn't download the update. Check your connection and try again, or get it "
                        + "from GitHub.")
                .setPositiveButton("Try again", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        start(activity, release);
                    }
                })
                .setNeutralButton("Open GitHub", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        openPage(activity, release);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Opens the release's page in the browser. */
    static void openPage(Context c, Updates.Release release) {
        try {
            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(release.page)));
        } catch (Exception e) {
            Toast.makeText(c, "No browser found", Toast.LENGTH_LONG).show();
        }
    }

    /** Android's reports on the install. Not exported, so no other app can send one. */
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // The normal case: Android wants the person to confirm, on the screen it sent along.
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            try {
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Exception e) {
                status = PackageInstaller.STATUS_FAILURE;
            }
        }
        // After a success this copy has been replaced, and after "Cancel" there is nothing to say.
        if (status == PackageInstaller.STATUS_SUCCESS || status == PackageInstaller.STATUS_FAILURE_ABORTED) return;
        String why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        Toast.makeText(context, "Couldn't install the update" + (why == null ? "" : ": " + why),
                Toast.LENGTH_LONG).show();
    }
}
