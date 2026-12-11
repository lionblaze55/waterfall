/*
 * Waterfall Launcher
 *
 * Layout follows Fokus Launcher's ui/components/MediaWidget.kt
 * (https://github.com/luantak/fokuslauncher), Copyright (C) Paul Scheduikat and Fokus
 * contributors, GPL-3.0-only: title, artist, then previous / play-pause / next and optional
 * like and save, sitting under the date like the other built-in header widgets.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Now-playing controls in the home screen header. */
final class MediaView extends LinearLayout {
    private final Look look;
    private final TextView title, artist;
    private final ImageView prev, play, next, like, save;
    private int playGlyph = -1;

    /**
     * Builds the title, artist and button row; hidden until {@link #bind} finds something playing.
     */
    MediaView(Context c, Look look) {
        super(c);
        this.look = look;
        setOrientation(VERTICAL);
        int g = look.mirrored ? Gravity.RIGHT : Gravity.LEFT;
        setGravity(g);

        LinearLayout text = new LinearLayout(c);
        text.setOrientation(VERTICAL);
        text.setGravity(g);
        title = new TextView(c);
        look.style(title, Look.HEADER_SP, look.text, true);
        artist = new TextView(c);
        look.style(artist, Look.CAPTION_SP + 1f, look.sub, false);
        artist.setPadding(0, Ui.dp(c, 2), 0, 0);
        for (TextView t : new TextView[]{title, artist}) {
            t.setSingleLine(true);
            t.setGravity(g);
            if (look.lite) {
                t.setEllipsize(TextUtils.TruncateAt.END);
            } else {
                t.setEllipsize(TextUtils.TruncateAt.MARQUEE);
                t.setMarqueeRepeatLimit(-1);
                t.setHorizontalFadingEdgeEnabled(true);
                t.setFadingEdgeLength(Ui.dp(c, 18));
                t.setSelected(true);
            }
            text.addView(t, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        text.setPadding(Ui.dp(c, 6), Ui.dp(c, 2), Ui.dp(c, 6), Ui.dp(c, 2));
        text.setBackground(Ui.pressable(Ui.withAlpha(look.text, 0.18f), Ui.dpf(c, 12)));
        text.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                WaterfallApp.self.media.openApp(getContext());
            }
        });
        addView(text, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(HORIZONTAL);
        row.setGravity(g | Gravity.CENTER_VERTICAL);
        if (look.mirrored) row.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        final MediaWatcher m = WaterfallApp.self.media;
        prev = button(row, Glyph.PREV, "Previous track", new Runnable() {
            @Override
            public void run() {
                m.previous();
            }
        });
        play = button(row, Glyph.PLAY, "Play or pause", new Runnable() {
            @Override
            public void run() {
                m.playPause();
            }
        });
        next = button(row, Glyph.NEXT, "Next track", new Runnable() {
            @Override
            public void run() {
                m.next();
            }
        });
        like = button(row, Glyph.HEART, "Like", new Runnable() {
            @Override
            public void run() {
                m.custom(m.like);
            }
        });
        save = button(row, Glyph.BOOKMARK, "Save", new Runnable() {
            @Override
            public void run() {
                m.custom(m.save);
            }
        });
        LayoutParams rlp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(c, 4);
        // Pull the first button's touch padding back so its glyph lines up with the text.
        if (look.mirrored) rlp.rightMargin = -Ui.dp(c, 6);
        else rlp.leftMargin = -Ui.dp(c, 6);
        addView(row, rlp);
        setVisibility(GONE);
    }

    /** A round, 46 by 42 dp touch target holding a glyph, with haptic feedback. */
    private ImageView button(LinearLayout row, int glyph, String label, final Runnable action) {
        ImageView b = new ImageView(getContext());
        b.setImageDrawable(new Glyph(glyph, look.text));
        b.setContentDescription(label);
        b.setBackground(Ui.pressable(Ui.withAlpha(look.text, 0.2f), Ui.dpf(getContext(), 22)));
        b.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.haptic(v, HapticFeedbackConstants.VIRTUAL_KEY);
                action.run();
            }
        });
        row.addView(b, new LayoutParams(Ui.dp(getContext(), 46), Ui.dp(getContext(), 42)));
        return b;
    }

    /** Shows the current session, or hides itself when nothing is playing. */
    void bind(MediaWatcher m, boolean enabled) {
        if (!enabled || !m.active()) {
            setVisibility(GONE);
            return;
        }
        setVisibility(VISIBLE);
        String t = m.title != null && m.title.length() > 0 ? m.title : null;
        String a = m.artist != null && m.artist.length() > 0 && !m.artist.equalsIgnoreCase(String.valueOf(t))
                ? m.artist : null;
        if (t == null) {
            AppEntry e = WaterfallApp.self.apps.findByPackage(m.pkg);
            t = e != null ? e.label : "Playing";
        }
        if (!TextUtils.equals(title.getText(), t)) title.setText(t);
        if (a == null) {
            artist.setVisibility(GONE);
        } else {
            artist.setVisibility(VISIBLE);
            if (!TextUtils.equals(artist.getText(), a)) artist.setText(a);
        }
        int pg = m.playing ? Glyph.PAUSE : Glyph.PLAY;
        if (pg != playGlyph) {
            playGlyph = pg;
            play.setImageDrawable(new Glyph(pg, look.text));
        }
        play.setAlpha(m.buffering ? 0.6f : 1f);
        enable(prev, m.canPrevious);
        enable(next, m.canNext);
        setButton(like, m.like, Glyph.HEART, Glyph.HEART_ON);
        setButton(save, m.save, Glyph.BOOKMARK, Glyph.BOOKMARK_ON);
    }

    /**
     * Dims a button the playing app doesn't support (38% opacity, the Material "disabled" level).
     */
    private static void enable(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.38f);
    }

    private void setButton(ImageView v, MediaActions.Button b, int off, int on) {
        if (b == null) {
            v.setVisibility(GONE);
            return;
        }
        v.setVisibility(VISIBLE);
        v.setImageDrawable(new Glyph(b.active ? on : off, b.active ? look.accent : look.text));
        v.setContentDescription(b.label);
    }
}
