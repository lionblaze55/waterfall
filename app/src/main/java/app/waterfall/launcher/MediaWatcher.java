/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;

import java.util.ArrayList;
import java.util.List;

/** Tracks the media session that is playing so the home screen can show inline controls. */
final class MediaWatcher {

    /** Told on the main thread when the playing track, play state or available buttons change. */
    interface Listener {
        void onMediaChanged();
    }

    private final WaterfallApp app;
    private final ArrayList<Listener> listeners = new ArrayList<>();
    private final ArrayList<MediaController> watched = new ArrayList<>();
    private final ArrayList<MediaController.Callback> callbacks = new ArrayList<>();
    private MediaSessionManager msm;
    private boolean started;

    private MediaController current;
    String pkg;
    String title;
    String artist;
    boolean playing;
    boolean buffering;
    boolean canPrevious = true, canNext = true;
    MediaActions.Button like, save;
    private String signature = "";

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    watch(controllers);
                }
            };

    MediaWatcher(WaterfallApp app) {
        this.app = app;
    }

    void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** True while some media session is playing, or paused after playing. */
    boolean active() {
        return current != null && pkg != null;
    }

    /** Needs notification access; quietly does nothing without it. */
    void start() {
        if (started) return;
        try {
            msm = (MediaSessionManager) app.getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName cn = new ComponentName(app, NotifService.class);
            // Android only shares media sessions with apps that hold notification access; passing
            // our listener service's name is how it checks. Without access this throws, and the
            // controls simply never appear.
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn);
            started = true;
            watch(msm.getActiveSessions(cn));
        } catch (Throwable t) {
            started = false;
        }
    }

    /** Stops watching sessions (notification access was revoked). */
    void stop() {
        if (msm != null) {
            try {
                msm.removeOnActiveSessionsChangedListener(sessionsListener);
            } catch (Throwable ignored) {
            }
        }
        started = false;
        watch(null);
    }

    /** Re-registers callbacks on the current set of sessions, then picks which one to show. */
    private void watch(List<MediaController> controllers) {
        // Drop the callbacks on the old sessions before watching the new list, or a closed player
        // would keep calling back.
        for (int i = 0; i < watched.size(); i++) {
            try {
                watched.get(i).unregisterCallback(callbacks.get(i));
            } catch (Throwable ignored) {
            }
        }
        watched.clear();
        callbacks.clear();
        if (controllers != null) {
            for (MediaController c : controllers) {
                if (c == null) continue;
                MediaController.Callback cb = new MediaController.Callback() {
                    @Override
                    public void onPlaybackStateChanged(PlaybackState state) {
                        pick();
                    }

                    @Override
                    public void onMetadataChanged(MediaMetadata metadata) {
                        pick();
                    }

                    @Override
                    public void onSessionDestroyed() {
                        pick();
                    }
                };
                try {
                    c.registerCallback(cb, app.main);
                    watched.add(c);
                    callbacks.add(cb);
                } catch (Throwable ignored) {
                }
            }
        }
        pick();
    }

    /** A session's PlaybackState constant, or STATE_NONE if it has none. */
    private static int stateOf(MediaController c) {
        try {
            PlaybackState s = c.getPlaybackState();
            return s == null ? PlaybackState.STATE_NONE : s.getState();
        } catch (Throwable t) {
            return PlaybackState.STATE_NONE;
        }
    }

    /**
     * Chooses the session to show (playing first, then the one already shown if merely paused),
     * reads its details and notifies listeners if anything visible changed.
     */
    private void pick() {
        MediaController chosen = null;
        // Android lists active sessions most recent first, so the first one playing (or buffering)
        // is the one the person is most likely listening to.
        for (MediaController c : watched) {
            int st = stateOf(c);
            if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) {
                chosen = c;
                break;
            }
        }
        if (chosen == null && current != null) {
            // Keep showing a session we were already showing while it is merely paused.
            for (MediaController c : watched) {
                try {
                    if (c.getSessionToken().equals(current.getSessionToken())
                            && stateOf(c) == PlaybackState.STATE_PAUSED) {
                        chosen = c;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        String nPkg = null, nTitle = null, nArtist = null;
        boolean nPlaying = false, nBuffering = false, nPrev = true, nNext = true;
        MediaActions.Button nLike = null, nSave = null;
        if (chosen != null) {
            try {
                nPkg = chosen.getPackageName();
                PlaybackState ps = chosen.getPlaybackState();
                int st = ps == null ? PlaybackState.STATE_NONE : ps.getState();
                nPlaying = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING;
                nBuffering = st == PlaybackState.STATE_BUFFERING || st == PlaybackState.STATE_CONNECTING;
                // Apps say which buttons they support through a bit mask of actions. Some apps
                // report none at all, so "nothing advertised" means "show everything" rather than
                // "disable everything".
                long acts = ps == null ? 0 : ps.getActions();
                if (acts != 0) { // apps that advertise nothing get every button
                    nPrev = (acts & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0;
                    nNext = (acts & PlaybackState.ACTION_SKIP_TO_NEXT) != 0;
                }
                MediaMetadata md = chosen.getMetadata();
                if (md != null) {
                    // Players fill in different fields: try the display title, then the title; for
                    // the second line the artist, the album artist, then the display subtitle
                    // (podcast apps often put the show name there).
                    CharSequence t = md.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                    if (t == null || t.length() == 0) t = md.getText(MediaMetadata.METADATA_KEY_TITLE);
                    CharSequence a = md.getText(MediaMetadata.METADATA_KEY_ARTIST);
                    if (a == null || a.length() == 0) a = md.getText(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
                    if (a == null || a.length() == 0) a = md.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
                    nTitle = t == null ? null : t.toString();
                    nArtist = a == null ? null : a.toString();
                }
                nLike = MediaActions.find(ps, md, MediaActions.LIKE);
                nSave = MediaActions.find(ps, md, MediaActions.SAVE);
            } catch (Throwable t) {
                chosen = null;
                nPkg = null;
            }
        }
        // Players report progress many times a second. Comparing a signature of everything the
        // controls actually show means the home screen only redraws when something visible changes.
        String sig = nPkg + "|" + nTitle + "|" + nArtist + "|" + nPlaying + nBuffering + nPrev + nNext + "|"
                + (nLike == null ? "-" : nLike.action + nLike.active) + "|"
                + (nSave == null ? "-" : nSave.action + nSave.active);
        boolean changed = chosen != current || !sig.equals(signature);
        current = chosen;
        signature = sig;
        pkg = nPkg;
        title = nTitle;
        artist = nArtist;
        playing = nPlaying;
        buffering = nBuffering;
        canPrevious = nPrev;
        canNext = nNext;
        like = nLike;
        save = nSave;
        if (changed) {
            for (Listener l : new ArrayList<>(listeners)) l.onMediaChanged();
        }
    }

    /** Runs a like / save custom action. */
    void custom(MediaActions.Button b) {
        try {
            if (current != null && b != null) current.getTransportControls().sendCustomAction(b.action, b.extras);
        } catch (Throwable ignored) {
        }
    }

    /** Opens the playing app's own player screen, falling back to launching the app. */
    void openApp(android.content.Context c) {
        try {
            if (current != null && current.getSessionActivity() != null) {
                current.getSessionActivity().send();
                return;
            }
        } catch (Throwable ignored) {
        }
        AppEntry e = app.apps.findByPackage(pkg);
        if (e == null) return;
        try {
            app.apps.launcher.startMainActivity(e.cn, e.user, null, null);
        } catch (Throwable ignored) {
        }
    }

    /** Pauses if playing, plays if paused. */
    void playPause() {
        try {
            if (current == null) return;
            if (playing) current.getTransportControls().pause();
            else current.getTransportControls().play();
        } catch (Throwable ignored) {
        }
    }

    void next() {
        try {
            if (current != null) current.getTransportControls().skipToNext();
        } catch (Throwable ignored) {
        }
    }

    void previous() {
        try {
            if (current != null) current.getTransportControls().skipToPrevious();
        } catch (Throwable ignored) {
        }
    }
}
