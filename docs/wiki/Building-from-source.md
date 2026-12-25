# Building from source

`build.sh` turns the source into an APK in about ten seconds. It is one page of shell: Java compiles
the code, and the Android SDK's own tools do the rest. There is nothing to download while building.

## What to install

On Debian or Ubuntu:

```sh
sudo apt install openjdk-17-jdk-headless zip          # to build
sudo apt install junit4 libandroid-json-java python3-markdown   # for tools/check.sh
```

You also need parts of the Android SDK. If you have Android Studio, it's in `~/Android/Sdk`, and the
parts are under **Tools → SDK Manager**. Without it, download
[Google's command-line tools](https://developer.android.com/studio#command-line-tools-only), unzip
them to `~/Android/Sdk/cmdline-tools/latest`, and run:

```sh
~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager \
    "platforms;android-36" "build-tools;36.0.0" "platform-tools" "cmdline-tools;24.0"
```

The last one is only for Android lint, part of `tools/check.sh`. If your SDK is somewhere else, set
`ANDROID_HOME` to it.

These versions are fixed on purpose, so the project keeps building the same way for years. Downloads
can disappear, so if you maintain Waterfall, keep a copy of your SDK folder and your Java installer.

On a Mac or another Linux, `build.sh` works the same with any Java 17 or newer. `tools/test.sh` looks
for the test libraries in `/usr/share/java`; set `TEST_JARS` if yours are elsewhere.

## Building

```sh
git clone https://github.com/lionblaze55/waterfall.git
cd waterfall
./build.sh debug      # -> build/Waterfall-<version>-debug.apk
./build.sh install    # the same, installed on the connected phone
```

This is a test version called "Waterfall debug". It has its own id (`app.waterfall.launcher.debug`)
and its own settings, so it sits beside the Waterfall you use every day without touching it.

You can write the code in any editor.

## Tests and checks

```sh
tools/check.sh
```

builds the app, runs the tests and Android lint, and makes sure the docs and website match the code.
[[Testing and debugging]] explains each part.

## Signed builds

`./build.sh` on its own makes the release APK, signed with `signing/waterfall.jks`. That key isn't in
the repository: Android only installs an update when it is signed with the same key as the version
before it, so whoever has the key can publish an update. Without the key, the APK is left unsigned.

To make release builds of your own, create a key first:

```sh
mkdir -p signing
keytool -genkeypair -keystore signing/waterfall.jks -alias waterfall \
    -keyalg RSA -keysize 3072 -validity 10950
export WATERFALL_KS_PASS=the-password-you-chose
```

## Moving to a newer Android

The build keeps working with the versions named at the top of `build.sh`, so there is no need to
update them until Waterfall wants something from a newer Android. When it does:

1. Install the new parts with `sdkmanager`. Change `PLATFORM` and `BUILD_TOOLS` in `build.sh`, `LINT`
   in `tools/lint.sh`, and the same versions in `.github/workflows/check.yml`.
2. Run `tools/check.sh`.

`targetSdkVersion` in `AndroidManifest.xml` is a separate step. It changes how Android treats the app,
so read what the new version changes, raise it on its own, and test on a phone.

## Updating the built-in Arcticons

[[Common changes]] has the steps.
