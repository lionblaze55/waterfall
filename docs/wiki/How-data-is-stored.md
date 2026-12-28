# How data is stored

Everything Waterfall keeps lives in **one SharedPreferences file named `waterfall`**, read and
written by `Prefs` (and `Usage` for launch counts). There is no database and nothing is sent
anywhere. The only other files are the icon cache, which can always be rebuilt (see
[[How icons work]]), and backup files in a folder the person picks.

## Identifying an app

An app is stored by its key (`AppEntry.key`):

```
package/activity#profileSerial
```

for example `org.mozilla.firefox/org.mozilla.fenix.HomeActivity#0`. The first part is
`ComponentName.flattenToString()`. The number after `#` is Android's serial for the profile, so the
personal and work copies of an app are separate. Serials are only stable on one phone, which matters
for restoring a backup on another phone: personal apps (serial 0) carry over, work apps may not.

## Settings

Settings are ordinary values under the keys in `Prefs`, read with `b`, `i`, `s` and `l`, which fall
back to the default if a value is missing or has the wrong type. `Prefs.put` writes one and
increases `Prefs.version`, which makes the home screen rebuild (see [[How the home screen works]]).
A setting that was never changed isn't stored at all; the default lives in the code that reads it.

| Key | Holds |
| --- | --- |
| `text_mode` | `auto`, `light` or `dark` |
| `dim` | Wallpaper dim, in percent |
| `icon_size`, `text_size` | `s`, `m` or `l` |
| `font` | A system font family name |
| `icon_style` | `original`, `gray` or `themed` |
| `icon_pack` | A package name, `""` for none, or the built-in Arcticons id |
| `arcticons_generate` | Draw missing icons in the Arcticons style |
| `hide_icons`, `mirror`, `haptics`, `lite`, `alphabet` | Switches (`lite` is animation-free mode) |
| `accent` | `auto` or `#RRGGBB` |
| `show_clock`, `show_date`, `show_battery`, `show_alarm`, `show_event` | Header switches |
| `notif_preview`, `media_controls` | Notification previews, music controls |
| `swipe_up`, `swipe_down`, `double_tap`, `two_finger_up`, `two_finger_down` | Gesture action ids (`HomeActions.ACTION_IDS`) |
| `auto_launch`, `scroll_hides_keyboard` | Search behaviour |
| `search_engine` | An engine id from `SearchExtras.ENGINES` |
| `search_calc`, `search_settings`, `search_hidden`, `search_usage` | Search switches |
| `drawer_layout`, `grid_columns` | `list` or `grid`, and the column count |
| `clock_app` | App key the clock opens; `""` means work it out |
| `show_weather`, `show_aqi` | Weather beside the clock, and air quality after the temperature |
| `temp_unit` | `c` or `f`; unset means the region's unit |
| `weather_app` | App key the weather opens when the sending app isn't known; `""` means work it out |
| `setup_done` | The welcome card has been dealt with |

## The things people build

These are JSON strings (or a string set), handled by `Prefs.loadData` and the `save…` methods.
Each part is read in its own `try`, so a damaged value loses only that part.

| Key | Format |
| --- | --- |
| `favorites` | Array, in order. An app is `{"a": appKey}`; a folder is `{"f": id, "n": name, "apps": [appKey, …]}` |
| `hidden` | String set of app keys |
| `renames` | Object, `{appKey: label}` |
| `home_layout` | Array of block ids in order: `clock`, `date`, `glance`, `media`, and `w:<widgetId>` for widgets. Missing means the default order |
| `widgets` | Array of `{"id": appWidgetId, "h": heightDp}` |
| `pending_widget` | The widget id while adding one is in progress |
| `usage` | Object, `{appKey: [launches, lastLaunchMillis]}`; at most 400 apps (`Usage`) |
| `weather_seen` | When the last weather message arrived, whether it could be read, and the sender if known: `{"t", "ok", "p"}` (`Weather.Seen`). Shown in settings to help set up sharing |
| `update_popup`, `update_checked` | Whether the update popup is on (default yes), and when GitHub last answered a check (milliseconds) |
| `weather` | The latest reading from the weather app: `{"k": kelvin, "c": condition code, "q": air quality, "x": description, "r": received at, "p": sending app's package, when Android reported it}` (`Weather.Reading`). Written by `WeatherReceiver` without bumping `Prefs.version`, so it refreshes only the header |

## Backups

Backup bookkeeping uses keys starting with `backup_`:

| Key | Holds |
| --- | --- |
| `backup_uri` | The chosen folder (a document tree URI with a persisted permission) |
| `backup_freq` | `off`, `change`, `daily` or `weekly` (`AutoBackup.FREQ_IDS`) |
| `backup_keep` | How many files to keep (default 5) |
| `backup_last` | Time of the last successful backup |
| `backup_hash` | Hash of the last backed-up settings, so unchanged settings make no new file |
| `backup_error` | The last error message, shown in settings |

### File format

`Prefs.exportJson` writes:

```json
{
  "waterfall_backup": 1,
  "values": {
    "icon_size": {"t": "s", "v": "l"},
    "haptics": {"t": "b", "v": false},
    "hidden": {"t": "set", "v": ["com.example/.Main#0"]}
  }
}
```

- Every stored value is included, sorted by key so the same settings always give the same text.
- Each value carries its type (`b` boolean, `i` int, `s` string, `set` string set), because
  SharedPreferences needs it to write the value back. `1` is a format version.
- **Never exported** (`Prefs.deviceOnly`): `widgets` and `pending_widget` (widget ids only mean
  something on the phone that issued them), `weather` and `weather_seen` (just the latest data from
  the weather app), `update_checked` (this phone's last check)
  and every `backup_` key (they describe this phone's backups).
- Usage counts are included in the file, but left out of `backup_hash`, so opening apps alone
  doesn't produce a new backup.

`Prefs.importJson` writes values back key by key with the same exclusions. A setting that isn't in
the file keeps its current value, because the file only holds settings that had been changed.

### Automatic backups

`AutoBackup` uses JobScheduler (`BackupJob`):

- **Daily / weekly:** a periodic job.
- **When something changes:** `WaterfallApp.backupWatcher` sees each change; if
  `AutoBackup.worthBackingUp` (not usage, widgets or backup bookkeeping), it schedules a one-off
  job two minutes later, at most 15. Rescheduling the same job id pushes it back, so a burst of
  edits makes one backup.

Files are named `waterfall-backup-yyyy-MM-dd_HHmmss.json`, so sorting by name sorts by age, and the
oldest beyond `backup_keep` are deleted. They're created through the Storage Access Framework
(`DocumentsContract`), which is why any folder works, including SD cards and cloud folders.

## Resetting

`Prefs.resetSettings` removes every key except `favorites`, `hidden`, `renames`, `widgets`, `usage`,
`setup_done`, `pending_widget`, `weather`, `weather_seen`, `update_checked` and the `backup_` keys. Settings go back to their defaults; what the
person built stays.

## Adding something to store

See [[Common changes]]. In short: add a key constant in `Prefs`, read it with a default where it's
used, and think about whether it belongs in backups. A value tied to this phone goes in
`Prefs.deviceOnly`, the one rule that export, import and automatic backups all follow.
