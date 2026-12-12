/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Automatic backups into a folder the user picked with the system folder picker. Files are named
 * waterfall-backup-YYYY-MM-DD_HHMMSS.json so they sort by date; older ones beyond the chosen
 * count are deleted. Everything runs through Android's JobScheduler, so there is no background
 * service and no extra library.
 */
final class AutoBackup {
    private AutoBackup() {}

    static final String PREFIX = "waterfall-backup-";
    static final String SUFFIX = ".json";

    /** off | change | daily | weekly */
    static final String[] FREQ_IDS = {"off", "change", "daily", "weekly"};
    static final String[] FREQ_LABELS = {"Off", "When something changes", "Daily", "Weekly"};

    // Two JobScheduler jobs: a repeating one (daily or weekly) and a one-off that runs a couple of
    // minutes after a change. The ids just have to be unique within this app ("WA", "WB" in hex).
    private static final int JOB_PERIODIC = 0x5741;
    private static final int JOB_SOON = 0x5742;
    private static final long DAY = 24L * 3600L * 1000L;

    /** A backup file found in the folder. */
    static final class Entry {
        String name;
        Uri uri;
    }

    // ---- folder ------------------------------------------------------------------------------

    /** The folder the user picked for backups, or null if none. */
    static Uri folder(Prefs p) {
        String s = p.s(Prefs.BACKUP_URI, "");
        return s.length() == 0 ? null : Uri.parse(s);
    }

    /** Keeps read/write access to the picked folder across reboots and saves it. */
    static boolean setFolder(Context c, Prefs p, Uri tree) {
        try {
            // The folder comes from Android's folder picker (Storage Access Framework), which
            // grants access to that one folder only, so Waterfall needs no storage permission. The
            // grant normally ends at reboot unless it is "taken" like this. The previous folder's
            // grant is released so they don't pile up.
            c.getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Throwable t) {
            return false;
        }
        Uri old = folder(p);
        if (old != null && !old.equals(tree)) {
            try {
                c.getContentResolver().releasePersistableUriPermission(old,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
        }
        p.sp.edit().putString(Prefs.BACKUP_URI, tree.toString()).putString(Prefs.BACKUP_ERROR, "")
                .putString(Prefs.BACKUP_HASH, "").apply();
        return true;
    }

    /** "Documents/Waterfall" rather than a content:// address. */
    static String folderLabel(Uri tree) {
        if (tree == null) return null;
        try {
            String id = DocumentsContract.getTreeDocumentId(tree);
            int colon = id.indexOf(':');
            String path = colon >= 0 ? id.substring(colon + 1) : id;
            String vol = colon >= 0 ? id.substring(0, colon) : "";
            if (path.length() == 0) path = "primary".equals(vol) ? "Internal storage" : vol;
            else if (!"primary".equals(vol) && vol.length() > 0) path = vol + "/" + path;
            return path;
        } catch (Throwable t) {
            return tree.getLastPathSegment();
        }
    }

    // ---- scheduling ----------------------------------------------------------------------------

    /** Makes the scheduled job match the current settings. Cheap; safe to call often. */
    static void schedule(Context c, Prefs p) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        String freq = p.s(Prefs.BACKUP_FREQ, "off");
        if ("off".equals(freq) || folder(p) == null) {
            js.cancel(JOB_PERIODIC);
            js.cancel(JOB_SOON);
            return;
        }
        // "When something changes" still keeps a daily safety net.
        long period = "weekly".equals(freq) ? 7 * DAY : DAY;
        try {
            // Rescheduling a periodic job restarts its timer, so leave it alone if one with the
            // right interval already exists. Otherwise calling this on every settings change would
            // keep postponing the backup forever.
            for (JobInfo j : js.getAllPendingJobs()) {
                if (j.getId() == JOB_PERIODIC && j.getIntervalMillis() == period) return;
            }
        } catch (Throwable ignored) {
        }
        try {
            js.schedule(new JobInfo.Builder(JOB_PERIODIC, new ComponentName(c, BackupJob.class))
                    .setPeriodic(period)
                    .setPersisted(true)
                    .build());
        } catch (Throwable ignored) {
        }
    }

    /**
     * In "when something changes" mode: back up a couple of minutes after the last change.
     * Rescheduling the same job id pushes it back, so a burst of edits makes one backup.
     */
    static void changed(Context c, Prefs p) {
        if (!"change".equals(p.s(Prefs.BACKUP_FREQ, "off")) || folder(p) == null) return;
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        try {
            js.schedule(new JobInfo.Builder(JOB_SOON, new ComponentName(c, BackupJob.class))
                    .setMinimumLatency(2 * 60 * 1000L)
                    .setOverrideDeadline(15 * 60 * 1000L)
                    .setPersisted(true)
                    .build());
        } catch (Throwable ignored) {
        }
    }

    /** Keys whose changes are worth a backup: not usage counts, not backup bookkeeping. */
    static boolean worthBackingUp(String key) {
        return key != null && !Prefs.deviceOnly(key) && !Prefs.USAGE.equals(key);
    }

    // ---- writing --------------------------------------------------------------------------------

    /**
     * Writes a backup unless nothing changed since the last one (when {@code force} is false).
     * Runs on a background thread. Returns an error message, or null on success.
     */
    static String run(Context c, Prefs p, boolean force) {
        Uri tree = folder(p);
        if (tree == null) return "No backup folder is set";
        SharedPreferences.Editor ed = p.sp.edit();
        try {
            String json = p.exportJson();
            // The file includes usage counts, but the "has anything changed?" check leaves them
            // out: opening apps changes the counts constantly, and that alone shouldn't produce a
            // new backup every day.
            String hash = Integer.toHexString(p.exportJson(false).hashCode());
            if (!force && hash.equals(p.s(Prefs.BACKUP_HASH, ""))) {
                return null; // unchanged: no new file
            }
            ContentResolver cr = c.getContentResolver();
            // Files in a picked folder are created through DocumentsContract, not java.io.File.
            // Names carry the date and time, so sorting them by name sorts them by age.
            Uri dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            String name = PREFIX + new SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(new Date()) + SUFFIX;
            Uri doc = DocumentsContract.createDocument(cr, dir, "application/json", name);
            if (doc == null) throw new IllegalStateException("couldn't create file");
            OutputStream out = cr.openOutputStream(doc, "w");
            if (out == null) throw new IllegalStateException("couldn't open file");
            try {
                out.write(json.getBytes("UTF-8"));
            } finally {
                out.close();
            }
            prune(c, tree, p.i(Prefs.BACKUP_KEEP, 5));
            ed.putLong(Prefs.BACKUP_LAST, System.currentTimeMillis()).putString(Prefs.BACKUP_HASH, hash)
                    .putString(Prefs.BACKUP_ERROR, "").apply();
            return null;
        // The folder was deleted, the SD card removed, or access revoked. The message is saved so
        // the settings screen can show it under the backup rows.
        } catch (SecurityException e) {
            String msg = "Waterfall lost access to the backup folder. Pick it again.";
            ed.putString(Prefs.BACKUP_ERROR, msg).apply();
            return msg;
        } catch (Throwable t) {
            String msg = "Couldn’t write to the backup folder"
                    + (t.getMessage() == null ? "" : " (" + t.getMessage() + ")");
            ed.putString(Prefs.BACKUP_ERROR, msg).apply();
            return msg;
        }
    }

    /** Newest first. */
    static List<Entry> list(Context c, Uri tree) {
        ArrayList<Entry> out = new ArrayList<>();
        if (tree == null) return out;
        Cursor cur = null;
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                    DocumentsContract.getTreeDocumentId(tree));
            cur = c.getContentResolver().query(children, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            while (cur != null && cur.moveToNext()) {
                String name = cur.getString(1);
                // Only Waterfall's own backups are listed, and so only they can ever be pruned;
                // anything else the person keeps in that folder is left alone.
                if (name == null || !name.startsWith(PREFIX) || !name.endsWith(SUFFIX)) continue;
                Entry e = new Entry();
                e.name = name;
                e.uri = DocumentsContract.buildDocumentUriUsingTree(tree, cur.getString(0));
                out.add(e);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        Collections.sort(out, new java.util.Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return b.name.compareTo(a.name);
            }
        });
        return out;
    }

    /** Deletes all but the newest {@code keep} backups; 0 keeps everything. */
    private static void prune(Context c, Uri tree, int keep) {
        if (keep <= 0) return;
        List<Entry> all = list(c, tree);
        for (int i = keep; i < all.size(); i++) {
            try {
                DocumentsContract.deleteDocument(c.getContentResolver(), all.get(i).uri);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Reads a backup file as text, refusing anything over 4 MB (a real backup is a few KB). */
    static String read(Context c, Uri doc) throws Exception {
        InputStream in = c.getContentResolver().openInputStream(doc);
        if (in == null) throw new IllegalStateException("couldn't open file");
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 4 * 1024 * 1024) throw new IllegalStateException("file too large");
            }
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

    /** "waterfall-backup-2026-12-10_215630.json" as "2026-12-10 21:56". */
    static String prettyName(String name) {
        String s = name.substring(PREFIX.length(), name.length() - SUFFIX.length());
        if (s.length() >= 15 && s.charAt(10) == '_') {
            return s.substring(0, 10) + " " + s.substring(11, 13) + ":" + s.substring(13, 15);
        }
        return s;
    }
}
