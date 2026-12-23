# Releasing Waterfall

The steps for putting out a new version, in order. You build and sign it; GitHub publishes it
(step 5). A release takes about half an hour, most
of it testing on a phone.

## Before you start

- `main` builds and the **check** workflow on GitHub is green.
- You have the release signing key, `signing/waterfall.jks`, and its password. Every release must be
  signed with this same key, or Android refuses to install it over the previous version and people
  have to uninstall (losing their setup) to update.

Keep a copy of the key somewhere safe outside this folder, such as a password manager or an
encrypted backup. It is deliberately left out of git, and there is no way to recover it.

## 1. Bump the version

```sh
python3 tools/bump_version.py 1.8.0
```

This sets the new version in `build.sh` and `app/build.gradle` (the versionCode goes up by one), and
adds empty entries to `CHANGELOG.md` and the F-Droid changelog.

Pick the number by what changed: the last part for fixes only (1.7.1), the middle part for new
features (1.8.0), the first part for big changes in how the app works (2.0.0).

## 2. Write the release notes

- `CHANGELOG.md`: what changed, for people reading the repo. Lead with what users will notice.
- `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`: a short version for app stores,
  500 characters at most.

## 3. Run every check

```sh
tools/check.sh --release
```

This builds the APK, runs the tests and the lint checks, and confirms that the version numbers and
both changelogs agree. Run `python3 site/build.py` first, so the website's changelog and download
pages have the new notes. It fails while the placeholder text from step 1 is still there.

## 4. Test on a real phone

The UI has no automated tests, so try it by hand. Install over the previous release so you test the
update path, not a fresh install:

```sh
adb install -r build/Waterfall-1.8.0.apk
```

Smoke test (about ten minutes):

- [ ] The home screen comes up with your favorites, clock, date and battery.
- [ ] Swipe up: search opens and the keyboard rises. Type part of an app name, a sum (`12*3`) and a
      timer (`5m`); each shows the right result.
- [ ] Slide along the alphabet: the list jumps and the letters bulge. Slide inward, pick an app,
      let go: it opens.
- [ ] Swipe a favorite sideways: its menu opens with notifications and shortcuts.
- [ ] Long-press empty space → Add widget: the picker shows previews; adding one works.
- [ ] Music playing: controls appear in the header and play/pause works.
- [ ] Settings → Look → Animation-free mode on: everything still works, with no animations.
- [ ] Settings → Backup → Back up now: a new file appears in the folder.
- [ ] Whatever this release changed, tried properly.

If you can, also try a second phone with a different Android version, or a small, slow one.

## 5. Commit, push and drop

```sh
git add -A
git commit -m "Waterfall 1.8.0"
git push
tools/drop-release.sh
```

`tools/drop-release.sh` runs every check (`tools/check.sh --release`), builds the APK signed with
your release key, and force-pushes it to the `apk-drop` branch along with its version and the `main`
commit it was built from. The **Publish APK** workflow on that branch (`tools/publish-apk.yml`,
copied there by the script) checks the APK is signed with the release key and publishes
**Waterfall 1.8.0** tagged `v1.8.0` on that commit, with the APK, its SHA-256 file, and notes made
from `CHANGELOG.md` by `tools/release_notes.py` (run it yourself to preview them). Watch it on the
Actions tab; it takes about a minute. The website's download buttons point to the latest release,
so they update too.

The signing key never leaves your machine, and the branch only ever holds the latest drop, so it
doesn't grow. A version that already has a release is never published twice, so it's safe to run
the script again after a failure.

**Fully on GitHub, if you'd rather.** If the repository secrets `SIGNING_KEY` (the output of
`base64 -w0 signing/waterfall.jks`) and `SIGNING_PASSWORD` are set under **Settings → Secrets and
variables → Actions**, the **release** workflow (`.github/workflows/release.yml`) builds, signs and
publishes by itself as soon as the version bump reaches `main`, and there's no need to run the
script. Without the secrets it skips quietly.

## 6. Publishing by hand

Only needed if GitHub Actions is down.

1. On GitHub, go to **Releases → Draft a new release**, type the tag `v1.8.0` and choose to create it
   on publish, targeting `main`.
2. Title it **Waterfall 1.8.0** and paste in the output of
   `python3 tools/release_notes.py 1.8.0 build/Waterfall-1.8.0.apk`.
3. Attach `build/Waterfall-1.8.0.apk`, the one you built and signed with the release key. Never
   attach the test APK from the **check** workflow: it is signed with a throwaway key.
4. Publish.

## 7. Afterwards

- If the look changed, update the screenshots: the README, `docs/index.html` and, once the app is
  listed there, F-Droid's `fastlane/.../images/phoneScreenshots/`.
- If a setting was added or changed, check `docs/wiki/Settings.md` and the page about that feature.
- Keep an eye on new issues for a few days: problems on phones you didn't test show up here.

## If something goes wrong

- **A bad release is out:** don't delete it. Fix the problem and release the next patch version
  (1.8.1) as soon as you can. People who already updated can only move forward, because Android
  won't install a lower versionCode over a higher one.
- **Wrong APK attached:** edit the release, delete the asset and upload the right one.
- **The tag points at the wrong commit:** delete the release and the tag on GitHub, then run the
  release workflow again from the Actions tab (or publish by hand, step 6).
