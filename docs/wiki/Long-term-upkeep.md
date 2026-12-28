# Long-term upkeep

How to look after Waterfall for years without it taking over your life. Most of the time there is
nothing to do: the app has no libraries to update, and the build tools stay at the version you have.

## Keep these safe

Lose one of these and it can't be replaced, or only with a lot of trouble. Keep two copies, in
different places.

| What | Why |
| --- | --- |
| `signing/waterfall.jks` and its password | Without the key nobody can update from the version they have. Everyone would have to uninstall, and lose their setup |
| Your Android SDK folder and your Java installer | So you can still build if the downloads disappear. The versions are at the top of `build.sh` and `tools/lint.sh` |
| Access to the GitHub account | Updates and the website both come from there. Turn on two-factor sign-in and save the recovery codes |

## Every few months

- Read new issues. [[Testing and debugging]] has a table that goes from a symptom to the file.
- Look at the Actions tab on GitHub. If the last run is old, start one with **Re-run all jobs** to see
  whether it still works.

## Once a year

A new Android version comes out about once a year. When it does:

1. Install Waterfall on it, on a phone or an emulator, and go through the smoke test in
   [[Releasing]]. Most years nothing needs changing.
2. Read Android's list of
   [behaviour changes for all apps](https://developer.android.com/about/versions) for that version.
   Look for: launchers, notifications, widgets, background work, exact alarms and gestures.
3. Fix what broke. New features can wait until you want them.

You don't have to build against the new version. If you want to use something new in it, see "Moving to
a newer Android" in [[Building from source]].

## Every few years: raise targetSdkVersion

`targetSdkVersion` in `AndroidManifest.xml` tells Android which version's rules Waterfall is ready for.
It's now 33 (Android 13). An app with an old target keeps working, but Android eventually warns about
it, and new phones refuse to install apps whose target is very old. (Android 15, for example, refuses
anything below 24.)

Raise it one version at a time. For each, read the "Behavior changes: apps targeting Android …" page,
change the number, and do the whole smoke test. These are the changes already known to matter here:

| Target | What to do in Waterfall |
| --- | --- |
| 34 (Android 14) | Check the receivers registered in code (`HomeActivity`, `WaterfallApp`). Ones for system broadcasts are fine; any other needs `RECEIVER_EXPORTED` or `RECEIVER_NOT_EXPORTED` |
| 35 (Android 15) | Every screen draws behind the status and navigation bars. The home screen already handles that (`HomeActivity.applyInsets`); `SettingsList` and `WidgetPickerActivity` need the same kind of padding |
| 36 (Android 16) | `onBackPressed` is no longer called. Move `HomeActivity.onBackPressed` to `OnBackInvokedCallback`, or set `android:enableOnBackInvokedCallback="false"` in the manifest while you do |

## What Waterfall depends on

Things other people run, and what to do if one goes away. None of them can stop the app itself from
working, only the part named here.

| What | Used for | If it goes away |
| --- | --- | --- |
| GitHub releases | The update check, downloads and the website's download button | Change `Updates.LATEST` **before** the old address stops, and put out a release from the old place, so people get a version that looks in the new one |
| Google's developer verification | From 2027, phones with Google's apps make it harder to install apps from developers who haven't registered with Google | Register the app's name and signing certificate. See [developer verification](https://developer.android.com/developer-verification) for the current rules |
| GitHub Actions | The checks on every push, and publishing | You can do both by hand: `tools/check.sh`, and "Publishing by hand" in [[Releasing]] |
| The actions in `.github/workflows/check.yml` and `tools/publish-apk.yml` | Steps inside GitHub Actions | GitHub warns on the run's page when one is too old. Change the number after the `@` to the newest version |
| Gadgetbridge's weather message | The weather beside the clock | See [[How weather and updates work]] |
| Search engine addresses | Web search | Change the address in `SearchExtras.ENGINES` |
| The Arcticons project | New icons | Nothing breaks: the icons are inside the app |
| Two hidden Android features | Opening the notification shade (`HomeActions.expandStatusBar`), and text colour on Android 8.1 to 11 (`Look.colorHints`) | Both do nothing if Android removes them. Swiping down would stop opening notifications |

## Saying no

The surest way to keep this easy is to keep it small. Before adding something, ask:

- Would most people who use Waterfall use it?
- Could a better default do the job without a setting?
- Will you still want to test it in ten years?

Taking something out is a good change too. "Remove a feature" in [[Common changes]] has the steps.

## Handing it over

If someone else takes over, they need:

1. The signing key and its password, sent privately and never through GitHub or email in plain text.
2. Access to the repository, with permission to push to `main` and to publish releases.
3. The registration with Google, if there is one, moved to their name.
4. An hour with you, or [[Developer guide]] and [[Your first change]].

If nobody takes over, say so at the top of the README. The licence lets anyone carry on with a copy,
but without the key theirs will be a separate app: "Make your own version" in [[Common changes]] says
how.
