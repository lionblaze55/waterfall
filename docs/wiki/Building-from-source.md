# Building from source

Waterfall has no dependencies besides the Android framework and builds with free tools from
Debian or Ubuntu `main`. No Gradle or Google SDK download is needed.

```sh
sudo apt install default-jdk-headless aapt apksigner zipalign dalvik-exchange \
     libandroid-23-java android-sdk-platform-23 zip
./build.sh                    # -> build/Waterfall-<version>.apk
```

The first build creates a signing key in `signing/`. Keep that folder safe and out of version
control: Android only installs an update over an existing install when both are signed with the
same key. Set `WATERFALL_KS_PASS` to use your own keystore password.

## Tests

```sh
sudo apt install libandroid-json-java
./build.sh && tests/run.sh
```

The tests run on a desktop JVM and cover favorites and folders, backups and resets, the home
layout order, search ranking and quick answers, the line-icon tracer and the Arcticons data. The
UI has no automated tests; try changes on a phone.

## Android Studio

`build.gradle` and `settings.gradle` are included so the project opens in Android Studio. That
route is a convenience and isn't tested; `build.sh` is the supported build.

## Updating the built-in Arcticons

```sh
pip install svgelements
git clone --depth 1 https://github.com/Arcticons-Team/Arcticons.git
python3 tools/arcticons/build_assets.py Arcticons
```

This rewrites `app/src/main/assets/arcticons/`. Note the Arcticons commit you used in
`NOTICE.md`.

## Finding your way around the code

Read `ARCHITECTURE.md` first. Every class has a doc comment saying what it is for.
