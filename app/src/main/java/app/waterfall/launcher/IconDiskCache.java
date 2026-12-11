/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Finished icons saved as small PNGs, so after a restart icons load from disk instead of being
 * redrawn: no loading other apps' resources, no vector drawing, no line-icon tracing. One folder
 * per icon setup (size, style, pack, colour), so a change of setup never shows stale icons.
 * All methods run on background threads.
 */
final class IconDiskCache {
    private final File root;
    private volatile File dir;

    IconDiskCache(Context c) {
        root = new File(c.getCacheDir(), "icons");
    }

    /** Switches to the folder for this setup and deletes the folders of old setups. */
    void use(String config) {
        File d = new File(root, Integer.toHexString(config.hashCode()));
        dir = d;
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        File[] old = root.listFiles();
        if (old == null) return;
        for (File f : old) {
            if (!f.equals(d)) deleteTree(f);
        }
    }

    /**
     * A safe file name for an icon key: anything other than letters, digits, "." and "-" becomes
     * "_".
     */
    private static String fileName(String key) {
        StringBuilder b = new StringBuilder(key.length() + 4);
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            b.append(Character.isLetterOrDigit(c) || c == '.' || c == '-' ? c : '_');
        }
        return b.append(".png").toString();
    }

    Bitmap get(String key) {
        File d = dir;
        if (d == null) return null;
        File f = new File(d, fileName(key));
        if (!f.isFile()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
            if (b == null) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Saves an icon. Writes to a temporary file first, so a crash never leaves a half-written PNG.
     */
    void put(String key, Bitmap bmp) {
        File d = dir;
        if (d == null || bmp == null) return;
        File f = new File(d, fileName(key));
        File tmp = new File(d, fileName(key) + ".tmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.close();
            out = null;
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(f);
        } catch (Throwable t) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        } finally {
            try {
                if (out != null) out.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Drops every saved icon of an app (it was updated, changed or removed). */
    void forgetPackage(String pkg) {
        File d = dir;
        if (d == null || pkg == null) return;
        String prefix = fileName(pkg).replace(".png", "") + "_";
        File[] files = d.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.getName().startsWith(prefix)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    /**
     * Deletes every icon for the current setup (used when the icon pack app itself was updated).
     */
    void clearAll() {
        File d = dir;
        if (d == null) return;
        File[] files = d.listFiles();
        if (files == null) return;
        for (File f : files) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    /** Deletes a file, or a folder and everything in it. */
    private static void deleteTree(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
