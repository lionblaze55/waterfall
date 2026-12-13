/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.AlertDialog;

import android.content.DialogInterface;

import android.content.Intent;

import android.graphics.Bitmap;

import android.graphics.drawable.BitmapDrawable;

import android.graphics.drawable.Drawable;

import android.net.Uri;

import android.text.InputType;

import android.view.View;

import android.view.ViewGroup;

import android.view.WindowManager;

import android.widget.EditText;

import android.widget.FrameLayout;

import android.widget.ImageView;

import java.util.List;

/**
 * The pop-up cards on the home screen: an app's menu, folders, the long-press menu on empty space,
 * renaming, and picking a clock app.
 */
final class HomeMenus {
    private final HomeActivity home;

    HomeMenus(HomeActivity home) {
        this.home = home;
    }

    /** The app's icon if it is already in memory, for menu titles; null rather than waiting. */
    Drawable iconDrawable(AppEntry e) {
        if (home.look.hideIcons) return null;
        Bitmap b = home.app.icons.peek(e);
        return b == null ? null : new BitmapDrawable(home.getResources(), b);
    }

    /**
     * An app's menu: up to four notifications, up to five app shortcuts, then favorite, folder,
     * rename, hide, app info and uninstall.
     */
    void showAppSheet(final AppEntry e, final View anchor, final Prefs.Fav inFolder) {
        final Sheet s = home.newSheet();
        s.title(iconDrawable(e), e.label);

        // The card is built top to bottom: title, the app's newest notifications (up to four; tap
        // opens, X dismisses), the app's own shortcuts (up to five), then Waterfall's actions for
        // it. Dividers only appear after groups that are actually there.
        List<NotifStore.Item> notes = home.app.notifs.get(e);
        int shown = 0;
        for (final NotifStore.Item it : notes) {
            if (shown++ >= 4) break;
            boolean hasTitle = it.title != null && it.title.length() > 0;
            s.row(null, false, hasTitle ? it.title : it.text, hasTitle ? it.text : null, new Runnable() {
                @Override
                public void run() {
                    NotifService.open(it);
                }
            }, null, new Runnable() {
                @Override
                public void run() {
                    NotifService.dismiss(it);
                    s.dismiss(true);
                }
            });
        }
        if (shown > 0) s.divider();

        List<Shortcuts.Sc> shortcuts = Shortcuts.query(home, e, 5, !home.look.hideIcons);
        for (final Shortcuts.Sc sc : shortcuts) {
            s.row(sc.icon, !home.look.hideIcons, sc.label, null, new Runnable() {
                @Override
                public void run() {
                    if (!Shortcuts.start(home, sc, null)) {
                        Ui.toast(home, "Couldn’t open that shortcut");
                    }
                }
            }, null, null);
        }
        if (!shortcuts.isEmpty()) s.divider();

        // The actions depend on where the app is: not a favorite yet offers "Add to favorites"; a
        // favorite offers moving it into a folder (or out of the one it is in) and removing it.
        final Prefs.Fav folder = home.prefs.folderOf(e.key);
        if (!home.prefs.isFavorite(e.key)) {
            s.action("Add to favorites", new Runnable() {
                @Override
                public void run() {
                    home.prefs.addFavorite(e.key);
                    home.rebuildHome();
                    Ui.toast(home, e.label + " added to favorites");
                }
            });
        } else {
            if (folder != null) {
                s.action("Take out of “" + folder.name + "”", new Runnable() {
                    @Override
                    public void run() {
                        home.prefs.removeFromFolder(e.key, folder);
                        home.rebuildHome();
                    }
                });
            } else {
                s.action("Move to folder…", new Runnable() {
                    @Override
                    public void run() {
                        showFolderPicker(e, anchor);
                    }
                });
            }
            s.action("Remove from favorites", new Runnable() {
                @Override
                public void run() {
                    home.prefs.removeFavorite(e.key);
                    home.rebuildHome();
                }
            });
        }
        s.action("Rename", new Runnable() {
            @Override
            public void run() {
                promptText("Rename app", e.label, "Leave empty to restore the original name", new TextResult() {
                    @Override
                    public void onText(String text) {
                        home.app.apps.rename(e, text);
                    }
                });
            }
        });
        final boolean hidden = home.prefs.hidden.contains(e.key);
        s.action(hidden ? "Show in app list" : "Hide from app list", new Runnable() {
            @Override
            public void run() {
                if (hidden) home.prefs.hidden.remove(e.key);
                else home.prefs.hidden.add(e.key);
                home.prefs.saveHidden();
                home.refreshAll();
                if (!hidden) Ui.toast(home, "Hidden. Manage hidden apps in Waterfall settings.");
            }
        });
        s.action("App info", new Runnable() {
            @Override
            public void run() {
                try {
                    home.app.apps.launcher.startAppDetailsActivity(e.cn, e.user, null, null);
                } catch (Throwable t) {
                    Ui.toast(home, "Couldn’t open app info");
                }
            }
        });
        if (!e.isSystem()) {
            s.action("Uninstall", new Runnable() {
                @Override
                public void run() {
                    Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + e.pkg));
                    i.putExtra(Intent.EXTRA_USER, e.user);
                    home.safeStart(i);
                }
            });
        }
        s.show(anchor);
    }

    /** Lets the user move a favorite into an existing folder or a new one. */
    void showFolderPicker(final AppEntry e, View anchor) {
        Sheet s = home.newSheet();
        s.title(new Glyph(Glyph.FOLDER, home.look.cardText), "Move " + e.label + " to…");
        for (final Prefs.Fav f : home.prefs.favs) {
            if (!f.isFolder()) continue;
            s.action(f.name, new Runnable() {
                @Override
                public void run() {
                    home.prefs.moveToFolder(e.key, f);
                    home.rebuildHome();
                }
            });
        }
        s.action("New folder…", new Runnable() {
            @Override
            public void run() {
                promptText("New folder", "", "Folder name", new TextResult() {
                    @Override
                    public void onText(String text) {
                        String name = text.trim().length() == 0 ? "Folder" : text.trim();
                        home.prefs.newFolder(name, e.key);
                        home.rebuildHome();
                    }
                });
            }
        });
        s.show(anchor);
    }

    /** An open folder: its apps with their newest notification, plus rename and delete. */
    void showFolderSheet(final Prefs.Fav f, final View anchor) {
        Sheet s = home.newSheet();
        s.title(new Glyph(Glyph.FOLDER, home.look.cardText), f.name);
        List<AppEntry> members = home.membersOf(f);
        for (final AppEntry e : members) {
            List<NotifStore.Item> notes = home.app.notifs.get(e);
            CharSequence sub = notes.isEmpty() || !home.prefs.b(Prefs.NOTIF_PREVIEW, true) ? null : notes.get(0).line();
            ImageView iv = s.row(null, !home.look.hideIcons, e.label, sub, new Runnable() {
                @Override
                public void run() {
                    home.launch(e, null);
                }
            }, new Runnable() {
                @Override
                public void run() {
                    showAppSheet(e, anchor, f);
                }
            }, null);
            if (iv != null) {
                home.app.icons.bind(iv, e);
                if (iv instanceof IconView) ((IconView) iv).setDot(!notes.isEmpty(), home.look.accent);
            }
        }
        if (members.isEmpty()) {
            s.text("This folder is empty. Long-press a favorite and choose “Move to folder” to fill it.");
        }
        s.divider();
        s.action("Rename folder", new Runnable() {
            @Override
            public void run() {
                promptText("Rename folder", f.name, "Folder name", new TextResult() {
                    @Override
                    public void onText(String text) {
                        if (text.trim().length() == 0) return;
                        f.name = text.trim();
                        home.prefs.saveFavs();
                        home.rebuildHome();
                    }
                });
            }
        });
        s.action("Delete folder", new Runnable() {
            @Override
            public void run() {
                home.prefs.deleteFolder(f);
                home.rebuildHome();
            }
        });
        s.show(anchor);
    }

    /** Long-press on empty space: add widget, wallpaper, settings. */
    void showHomeMenu() {
        Sheet s = home.newSheet();
        s.title(null, "Waterfall");
        s.action("Add widget", new Runnable() {
            @Override
            public void run() {
                home.blocks.showWidgetPicker();
            }
        });
        s.action("Change wallpaper", new Runnable() {
            @Override
            public void run() {
                home.safeStart(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"));
            }
        });
        s.action("Waterfall settings", new Runnable() {
            @Override
            public void run() {
                home.openSettings();
            }
        });
        s.show(null);
    }

    /** Receives the text typed into {@link #promptText}. */
    interface TextResult {
        void onText(String text);
    }

    /** A dialog theme matching the system's light or dark mode. */
    int dialogTheme() {
        return Ui.isNight(home) ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    /** A one-line text dialog with the keyboard already up. */
    void promptText(String title, String initial, String hint, final TextResult result) {
        AlertDialog.Builder b = new AlertDialog.Builder(home, dialogTheme());
        final EditText edit = new EditText(b.getContext());
        edit.setSingleLine(true);
        edit.setText(initial);
        edit.setHint(hint);
        edit.setSelectAllOnFocus(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        FrameLayout wrap = new FrameLayout(b.getContext());
        int p = Ui.dp(home, 22);
        wrap.setPadding(p, Ui.dp(home, 8), p, 0);
        wrap.addView(edit, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        b.setTitle(title);
        b.setView(wrap);
        b.setNegativeButton(android.R.string.cancel, null);
        b.setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                result.onText(edit.getText().toString());
            }
        });
        AlertDialog d = b.create();
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        d.show();
    }

    /** Asks which app the weather should open and remembers the answer. */
    void showWeatherPicker(List<AppEntry> choices, boolean noneFound) {
        Sheet s = home.newSheet();
        s.title(null, "Which is your weather app?");
        s.text(noneFound ? "Pick the app the weather should open."
                : "Pick the app the weather should open. "
                + "You can change this later in Waterfall settings \u2192 Weather app.");
        for (final AppEntry e : choices) {
            ImageView iv = s.row(null, !home.look.hideIcons, e.label, null, new Runnable() {
                @Override
                public void run() {
                    home.prefs.put(Prefs.WEATHER_APP, e.key);
                    home.markSynced();
                    home.launch(e, null);
                }
            }, null, null);
            if (iv != null) home.app.icons.bind(iv, e);
        }
        s.show(null);
    }

    /** Asks which app the clock should open and remembers the answer. */
    void showClockPicker(List<AppEntry> choices, boolean noneFound) {
        Sheet s = home.newSheet();
        s.title(null, "Which is your clock app?");
        s.text(noneFound ? "Waterfall couldn\u2019t find a clock app, so pick the one the clock should open."
                : "Several clock apps are installed. Pick the one the clock and alarm should open. "
                + "You can change this later in Waterfall settings \u2192 Clock app.");
        for (final AppEntry e : choices) {
            ImageView iv = s.row(null, !home.look.hideIcons, e.label, null, new Runnable() {
                @Override
                public void run() {
                    home.prefs.put(Prefs.CLOCK_APP, e.key);
                    home.markSynced();
                    home.launch(e, null);
                }
            }, null, null);
            if (iv != null) home.app.icons.bind(iv, e);
        }
        s.show(null);
    }
}
