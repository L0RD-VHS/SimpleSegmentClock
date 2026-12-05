# Build Simple Segment Clock

Open this folder in Android Studio (the folder containing `settings.gradle`).
Use **JDK 17**, **Android SDK Platform 35**, and **Android SDK Build Tools 35.0.0**.
The wrapper selects Gradle 8.9; the Android Gradle plugin is pinned to 8.7.3.
On the first build, Gradle needs internet access to download its distribution and
build dependencies. The installed clock itself operates offline.

## Debug build

In Android Studio, install the requested SDK components through **SDK Manager**,
choose JDK 17 for Gradle, sync, then build or run the **app** configuration.
From the command line, set `JAVA_HOME` (JDK 17) and `ANDROID_HOME` (Android SDK),
then run the following from the project root:

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
bash gradlew assembleDebug lintDebug
```

On Windows, use `gradlew.bat assembleDebug lintDebug`. The resulting debug APK
is at `app/build/outputs/apk/debug/app-debug.apk`. With USB debugging enabled,
install the debug build on a test device with
`adb install -r app/build/outputs/apk/debug/app-debug.apk`.

The package ID is `com.b.redsegmentclock`; the name visible on the phone is
**Simple Segment Clock**. v1.4 uses Android API 23 as its minimum, targets API
28, and has version code 6. A debug build has a different signing identity
from the downloadable release. To keep the installed release and its saved
preferences, test your own differently signed build on an emulator or another device.

## Standalone logic tests

With a full JDK and Bash (including Git Bash on Windows), run:

```sh
bash qa/run-tests.sh
```

This compiles to a temporary directory and runs three offline suites for clock
formatting and geometry, preset/custom RGB handling, and the seasonal
CET/CEST sunrise/sunset schedule. The latter includes DST, leap days, year changes,
exact event boundaries, and seasonal sunrise and sunset reference checks.

The optional GitHub Actions workflow runs these tests, checks the Gradle
wrapper JAR, and builds and lints a debug APK. It needs no release keys and
does not publish an APK or a website.

## Signing a release

The downloadable APK is already signed. To build a new signed APK locally,
use Android Studio’s **Generate Signed Bundle / APK** wizard, or configure the
existing Gradle signing block with your own keystore. For the latter, copy
`signing.properties.example` to a private file **outside the repository**, set
`storeFile` to the absolute path of your keystore, and fill in its alias and
passwords. Pass the private file by path:

```sh
bash gradlew -PclockSigningProperties=/absolute/private/path/signing.properties assembleRelease lintRelease
```

The signed result is in `app/build/outputs/apk/release/app-release.apk`.
Without signing properties the release task produces an unsigned APK.
To ship an update over an existing install, keep its signing key and
application ID and increment `versionCode`.
