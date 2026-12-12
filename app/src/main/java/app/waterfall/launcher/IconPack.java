/*
 * Waterfall Launcher
 *
 * appfilter.xml handling (iconback / iconmask / iconupon / scale, calendar icons and the raw
 * resource fallback) adapted from KISS Launcher's icons/IconPackXML.java
 * (https://github.com/Neamar/KISS), Copyright (C) Neamar and KISS contributors, GPL-3.0-or-later.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.Drawable;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the de-facto standard appfilter.xml icon pack format (ADW / Nova style). */
final class IconPack {
    private static final String[] PACK_ACTIONS = {
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme",
            "org.adw.launcher.icons.ACTION_PICK_ICON",
    };

    final String pkg;
    private final Resources res;
    private final HashMap<String, String> map = new HashMap<>();
    private final HashMap<String, String> calendars = new HashMap<>();
    private final ArrayList<String> backs = new ArrayList<>();
    private String mask, upon;
    private float scale = 1f;

    private IconPack(String pkg, Resources res) {
        this.pkg = pkg;
        this.res = res;
    }

    /** Installed icon packs as package name to label, in discovery order. */
    static Map<String, String> installed(Context c) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        PackageManager pm = c.getPackageManager();
        for (String action : PACK_ACTIONS) {
            try {
                List<ResolveInfo> list = pm.queryIntentActivities(new Intent(action), 0);
                if (list == null) continue;
                for (ResolveInfo ri : list) {
                    if (ri.activityInfo == null) continue;
                    String p = ri.activityInfo.packageName;
                    if (out.containsKey(p)) continue;
                    CharSequence label = ri.activityInfo.applicationInfo.loadLabel(pm);
                    out.put(p, label == null ? p : label.toString());
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /** "package/activity", the form used to look activities up. */
    private static String key(ComponentName cn) {
        return cn.getPackageName() + "/" + cn.getClassName();
    }

    /** Parses "ComponentInfo{package/activity}" from appfilter.xml; null if malformed. */
    private static ComponentName parseComponent(String s) {
        if (s == null) return null;
        int a = s.indexOf('{'), b = s.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        return ComponentName.unflattenFromString(s.substring(a + 1, b));
    }

    /**
     * Reads an installed icon pack's appfilter.xml (from res/xml, res/raw or assets). Background
     * thread; null if it can't be read.
     */
    static IconPack load(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0) return null;
        InputStream in = null;
        try {
            Resources res = c.getPackageManager().getResourcesForApplication(pkg);
            IconPack pack = new IconPack(pkg, res);
            XmlPullParser parser;
            // Packs ship appfilter.xml in one of three places, tried in order: compiled into
            // res/xml (most packs), as a raw resource, or as a plain file in assets. Only the
            // format is shared, not the location.
            int id = res.getIdentifier("appfilter", "xml", pkg);
            if (id != 0) {
                parser = res.getXml(id);
            } else {
                int raw = res.getIdentifier("appfilter", "raw", pkg); // e.g. Icon Pack Studio
                in = raw != 0 ? res.openRawResource(raw) : res.getAssets().open("appfilter.xml");
                parser = Xml.newPullParser();
                parser.setInput(in, "UTF-8");
            }
            int type;
            while ((type = parser.next()) != XmlPullParser.END_DOCUMENT) {
                if (type != XmlPullParser.START_TAG) continue;
                String tag = parser.getName();
                // The tags that matter: <item> maps an activity to a drawable (the first mapping
                // wins if a pack lists one twice); <calendar> gives a drawable prefix that gets the
                // day of the month appended; <iconback>, <iconmask>, <iconupon> and <scale>
                // describe how to make icons for apps the pack doesn't cover (see generate()).
                if ("item".equals(tag)) {
                    ComponentName cn = parseComponent(parser.getAttributeValue(null, "component"));
                    String drawable = parser.getAttributeValue(null, "drawable");
                    if (cn != null && drawable != null && !pack.map.containsKey(key(cn))) {
                        pack.map.put(key(cn), drawable);
                    }
                } else if ("calendar".equals(tag)) {
                    ComponentName cn = parseComponent(parser.getAttributeValue(null, "component"));
                    String prefix = parser.getAttributeValue(null, "prefix");
                    if (cn != null && prefix != null) pack.calendars.put(key(cn), prefix);
                } else if ("iconback".equals(tag)) {
                    for (int i = 0; i < parser.getAttributeCount(); i++) {
                        if (parser.getAttributeName(i).startsWith("img")) pack.backs.add(parser.getAttributeValue(i));
                    }
                } else if ("iconmask".equals(tag)) {
                    pack.mask = parser.getAttributeValue(null, "img1");
                } else if ("iconupon".equals(tag)) {
                    pack.upon = parser.getAttributeValue(null, "img1");
                } else if ("scale".equals(tag)) {
                    String f = parser.getAttributeValue(null, "factor");
                    if (f == null && parser.getAttributeCount() > 0) f = parser.getAttributeValue(0);
                    try {
                        // Clamped so a broken pack can't shrink icons to nothing.
                        if (f != null) pack.scale = Math.max(0.2f, Math.min(1.5f, Float.parseFloat(f)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return pack;
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Whether the pack has a date-specific icon for this app (calendar1 ... calendar31). */
    boolean isCalendar(ComponentName cn) {
        return calendars.containsKey(key(cn));
    }

    boolean hasCalendars() {
        return !calendars.isEmpty();
    }

    /** A drawable from the pack by name, looked up in drawable then mipmap; null if missing. */
    private Drawable named(String name, int dpi) {
        if (name == null) return null;
        try {
            int id = res.getIdentifier(name, "drawable", pkg);
            if (id == 0) id = res.getIdentifier(name, "mipmap", pkg);
            if (id == 0) return null;
            return res.getDrawableForDensity(id, dpi, null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** The pack's own icon for this activity, including today's calendar icon. */
    Drawable iconFor(ComponentName cn, int dpi) {
        String k = key(cn);
        String prefix = calendars.get(k);
        if (prefix != null) {
            Drawable d = named(prefix + Calendar.getInstance().get(Calendar.DAY_OF_MONTH), dpi);
            if (d != null) return d;
        }
        return named(map.get(k), dpi);
    }

    /** True when the pack can restyle icons it doesn't cover. */
    boolean canGenerate() {
        return !backs.isEmpty() || mask != null || upon != null;
    }

    /**
     * Restyles an app's own icon with the pack's background, mask and overlay so uncovered apps
     * still match the pack. The background is picked per app, so it stays stable between runs.
     */
    Bitmap generate(Bitmap original, String appKey, int dpi) {
        int size = original.getWidth();
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // The usual ADW/Nova recipe: shrink the app's own icon by the pack's scale and centre it;
        // cut away the mask's opaque areas (DST_OUT); slide one of the pack's backgrounds in behind
        // (DST_OVER; the same app always gets the same background, picked by hashing its key); draw
        // the overlay on top.
        int inner = Math.round(size * scale);
        int off = (size - inner) / 2;
        c.drawBitmap(original, null, new android.graphics.Rect(off, off, off + inner, off + inner), p);
        Drawable m = named(mask, dpi);
        if (m != null) {
            Bitmap mb = toBitmap(m, size);
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            c.drawBitmap(mb, 0, 0, p);
            p.setXfermode(null);
        }
        if (!backs.isEmpty()) {
            Drawable b = named(backs.get(Math.abs(appKey.hashCode() % backs.size())), dpi);
            if (b != null) {
                Bitmap bb = toBitmap(b, size);
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OVER));
                c.drawBitmap(bb, 0, 0, p);
                p.setXfermode(null);
            }
        }
        Drawable u = named(upon, dpi);
        if (u != null) c.drawBitmap(toBitmap(u, size), 0, 0, p);
        return out;
    }

    /** Renders a drawable into a square bitmap. */
    private static Bitmap toBitmap(Drawable d, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, size, size);
        d.draw(new Canvas(b));
        return b;
    }
}
