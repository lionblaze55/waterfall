# Backups

A backup holds your favorites and folders, hidden and renamed apps, the order of the home screen
blocks, every setting and your usage history. It is a small JSON file you can read in any text
editor.

Widgets are **not** restored: Android ties each widget to the device that placed it. After a
restore, add your widgets again from the home screen.

## Automatic backups

1. Settings → Backup → **Backup folder**: choose a folder. It can be on the phone, an SD card,
   or a folder synced by another app (Nextcloud, Syncthing and so on). Waterfall only gets access
   to that one folder. If automatic backups were off, choosing a folder turns them on (daily) and
   makes the first backup straight away.
2. **Automatic backups**: *When something changes*, *Daily* or *Weekly*. "When something changes"
   also makes a daily check, in case a change was missed.
3. **Backups to keep**: the last 3, 5, 10 or 30, or all of them. Older ones are deleted.

An automatic backup is only written when something changed since the last one (opening apps
doesn't count), so there are no piles of identical files. **Back up now** always writes one. The
row underneath shows when the last backup was made, or the error if the last one failed (for
example when the folder was removed).

## Restoring

- **Restore from backup folder** lists the saved backups, newest first. Pick one and confirm.
- **Import settings** restores any Waterfall backup file you pick.

Restoring replaces your favorites, folders, hidden and renamed apps, usage history and every setting
saved in the backup. Your widgets and your backup folder settings stay as they are. A setting that
had never been changed when the backup was made isn't in the file, so it keeps whatever value it
has on this phone.

## Exporting by hand

**Export settings** saves a backup file wherever you choose, for example to send to yourself
or keep in cloud storage.

## Moving to a new phone

1. On the old phone: Settings → Backup → **Back up now** (or **Export settings**).
2. Copy the file to the new phone, or let your sync app do it.
3. Install Waterfall on the new phone, then **Import settings** and pick the file.
4. Add your widgets again.

Apps that aren't installed on the new phone are skipped quietly; they reappear in your favorites
once you install them.
