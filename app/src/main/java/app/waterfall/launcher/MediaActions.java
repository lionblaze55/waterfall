/*
 * Waterfall Launcher
 *
 * Translated to Java from Fokus Launcher's media/MediaCustomActionsReader.kt
 * (https://github.com/luantak/fokuslauncher), Copyright (C) Paul Scheduikat and Fokus
 * contributors, GPL-3.0-only.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.media.MediaMetadata;
import android.media.Rating;
import android.media.session.PlaybackState;
import android.os.Bundle;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * Finds a "like" and a "save" button among the custom actions a media app advertises (Spotify's
 * heart, YouTube Music's thumbs up, a podcast app's "add to library"), by keywords in the action
 * id and label, and works out whether each is currently on.
 */
final class MediaActions {
    private MediaActions() {}

    static final int LIKE = 0, SAVE = 1;

    /** A like or save button found among a media session's custom actions. */
    static final class Button {
        String action;
        String label;
        boolean active;
        Bundle extras;
    }

    // There is no standard "like" or "save" action in Android's media API: every app invents its
    // own custom actions. So this is guesswork by keyword, tuned against the apps people use most.
    // If an app's button isn't found or shows the wrong state, these lists are the place to adjust
    // (they are matched against the action id and its label, lower-cased).
    private static final String[][] KEYWORDS = {
            {"like", "thumb", "favorite", "favourite", "heart", "love", "add_to_liked", "liked_songs"},
            {"save", "library", "collection", "bookmark", "add_to_library", "add_to_collection", "add_song",
                    "your_episodes"},
    };
    private static final String[] ACTIVE_LABELS = {"remove from", "remove_from", "delete from", "delete_from",
            "unlike", "unsave", "remove"};
    private static final String[] INACTIVE_LABELS = {"add to", "add_to", "save to", "save_to", "download"};
    private static final HashSet<String> ACTIVE_KEYS = new HashSet<>(Arrays.asList("active", "enabled", "liked",
            "saved", "is_liked", "is_saved", "favorite", "favourite", "in_library", "checked", "selected"));
    private static final HashSet<String> INACTIVE_KEYS = new HashSet<>(Arrays.asList("inactive", "disabled",
            "unchecked", "unselected"));
    private static final HashSet<String> ACTIVE_VALUES = new HashSet<>(Arrays.asList("true", "1", "on", "yes",
            "liked", "saved", "active", "checked", "selected"));
    private static final HashSet<String> INACTIVE_VALUES = new HashSet<>(Arrays.asList("false", "0", "off", "no",
            "inactive", "unchecked", "unselected"));

    /**
     * The best-matching like ({@link #LIKE}) or save ({@link #SAVE}) action, or null. An action
     * that also matches the other kind more strongly is skipped.
     */
    static Button find(PlaybackState state, MediaMetadata md, int kind) {
        if (state == null) return null;
        List<PlaybackState.CustomAction> actions;
        try {
            actions = state.getCustomActions();
        } catch (Throwable t) {
            return null;
        }
        if (actions == null) return null;
        Button best = null;
        int bestScore = 0;
        for (PlaybackState.CustomAction a : actions) {
            String id = a.getAction() == null ? "" : a.getAction();
            String label = a.getName() == null ? "" : a.getName().toString();
            // Match against the id and the visible label together. Locale.ROOT keeps lower-casing
            // predictable on phones set to Turkish, where "I" would otherwise become a dotless ı.
            String hay = (id + " " + label).toLowerCase(Locale.ROOT);
            if (hay.trim().length() == 0) continue;
            int mine = score(hay, KEYWORDS[kind]), other = score(hay, KEYWORDS[1 - kind]);
            // Skip actions that match the other kind at least as well ("add to liked songs library"
            // is ambiguous) and keep the best match so far.
            if (mine <= 0 || other >= mine || mine <= bestScore) continue;
            Button b = new Button();
            b.action = id;
            b.extras = a.getExtras();
            b.active = active(hay, b.extras, md, kind);
            b.label = label.length() > 0 ? label : (kind == LIKE ? (b.active ? "Liked" : "Like")
                    : (b.active ? "Saved" : "Save"));
            best = b;
            bestScore = mine;
        }
        return best;
    }

    /** Keyword score: longer, more specific keywords count more. */
    private static int score(String hay, String[] words) {
        int s = 0;
        for (String w : words) if (hay.contains(w)) s += 10 + w.length();
        return s;
    }

    /**
     * Whether the button is currently on: from the action's extras, then the track's rating, then
     * its label ("Remove from library" means saved).
     */
    private static boolean active(String hay, Bundle extras, MediaMetadata md, int kind) {
        // Work out whether the button is on, from the most to the least reliable signal: a state
        // flag in the action's extras, the track's own rating (for likes), and finally the wording
        // of the label: an action offering to "remove" means the track is already saved.
        Boolean fromExtras = fromExtras(extras);
        if (fromExtras != null) return fromExtras;
        if (kind == LIKE && md != null) {
            try {
                Rating r = md.getRating(MediaMetadata.METADATA_KEY_USER_RATING);
                if (r != null) {
                    if (!r.isRated()) return false;
                    if (r.getRatingStyle() == Rating.RATING_HEART) return r.hasHeart();
                    if (r.getRatingStyle() == Rating.RATING_THUMB_UP_DOWN) return r.isThumbUp();
                }
            } catch (Throwable ignored) {
            }
        }
        // Liked or saved items usually offer "remove"; new ones offer "add" or "save".
        for (String p : INACTIVE_LABELS) if (hay.contains(p)) return false;
        for (String p : ACTIVE_LABELS) if (hay.contains(p)) return true;
        return false;
    }

    /** On/off state from well-known extras keys and values, or null if the extras say nothing. */
    private static Boolean fromExtras(Bundle extras) {
        if (extras == null) return null;
        try {
            for (String key : extras.keySet()) {
                String k = key.toLowerCase(Locale.ROOT);
                boolean inactiveKey = INACTIVE_KEYS.contains(k);
                if (!ACTIVE_KEYS.contains(k) && !inactiveKey) continue;
                Object v = extras.get(key);
                if (v instanceof Boolean) return inactiveKey != (Boolean) v;
                if (v instanceof Integer) {
                    int i = (Integer) v;
                    if (i == 1) return !inactiveKey;
                    if (i == 0) return false;
                }
                if (v instanceof String) {
                    String s = ((String) v).toLowerCase(Locale.ROOT);
                    if (ACTIVE_VALUES.contains(s)) return true;
                    if (INACTIVE_VALUES.contains(s)) return false;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
