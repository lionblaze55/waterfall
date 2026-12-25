# Building from source

Waterfall is a standard Android project, so the usual Android tools build it. The app itself has no
libraries; only its tests use a few.

## With Android Studio

1. Install [Android Studio](https://developer.android.com/studio). It brings Java and the Android SDK
   with it.
2. **File → New → Project from Version Control**, and paste
   `https://github.com/lionblaze55/waterfall.git`.
3. Wait for the first sync to finish. It downloads the build tools, once.
4. Plug in a phone with USB debugging on, or start an emulator, and press **Run**.

Run installs a debug build. It has its own id (`app.waterfall.launcher.debug`) and its own
settings, so it sits beside the Waterfall you use every day without touching it. In the app list
it's called "Waterfall debug".

## From the command line

You need Java 17 or newer and the Android SDK, with `ANDROID_HOME` pointing at it.

```sh
git clone https://github.com/lionblaze55/waterfall.git
cd waterfall
./gradlew assembleDebug       # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug        # the same, installed on the connected phone
```

`./gradlew` downloads the right version of Gradle by itself.

## Tests and checks

```sh
tools/check.sh
```

builds the app, runs the tests and Android's own checks, and makes sure the docs and website match
the code. It also needs `python3` and `python3-markdown`. [[Testing and debugging]] explains each
part.

## Signed builds

`./gradlew assembleRelease` signs the APK with `signing/waterfall.jks` if that file exists, and
leaves it unsigned if not. The key isn't in the repository: Android only installs an update when it
is signed with the same key as the version before it, so whoever has the key can publish an update.

To make release builds of your own, create a key first:

```sh
mkdir -p signing
keytool -genkeypair -keystore signing/waterfall.jks -alias waterfall \
    -keyalg RSA -keysize 3072 -validity 10950
export WATERFALL_KS_PASS=the-password-you-chose
```

## Updating the build tools

Two or three times a year, open the project in Android Studio and accept its offer to upgrade the
Android Gradle Plugin (**Tools → AGP Upgrade Assistant**). It changes the version in
`build.gradle.kts` and Gradle's own version. Then run `tools/check.sh`.

Google Play and new Android versions sometimes ask for a newer `targetSdk` in
`app/build.gradle.kts`. That one changes how Android treats the app, so read what the new version
changes, raise it on its own, and test on a phone.

## Updating the built-in Arcticons

[[Common changes]] has the steps.
