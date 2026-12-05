# Simple Segment Clock

An offline Android shelf clock with a classic red seven-segment face on pure black. Four scalable digits and a steady colon show the time in 24-hour **HH:MM**. The display stays awake while the app is open and turns to either landscape orientation. Originally built for the 1280 × 720 landscape display of the Lenovo A7000-A running Android 6.0.

![Unbranded phone in a bamboo stand showing 20:48 in classic red](docs/assets/phone-on-stand.webp)

**Website edition: Classic Red.** Open [the homepage](index.html) in a browser after extracting the package. The GitHub Pages entry in [docs/](docs/index.html) shows the same homepage. The [full website mockup](docs/assets/website-mockup.png) is included at its original resolution.

**[Signed Android APK, v1.4](docs/downloads/SimpleSegmentClock-1.4.apk)** · [App source ZIP](docs/downloads/SimpleSegmentClock-1.4-source.zip) · [SHA-256 checksums](docs/downloads/SHA256SUMS.txt)

## Install and use

On GitHub, open the APK link above and choose **Download raw file** if the file viewer opens. On the project website, **Download APK** downloads it directly. Open the file on the phone to install. Android 6 may ask you to allow installation from unknown sources under **Settings → Security**. If you already use the original app, install over it to keep your settings.

Tap the clock to open the controls. Pinch to resize the digits, or use the size slider. Choose from eight styles, nine named colors or Custom RGB. For the original look, choose **classic**, **Red** and **Glow Off**. For a custom face, adjust the glow or select another digit style.

**Sunrise / sunset brightness** is optional and starts off. It selects 70% brightness at sunrise and the screen's minimum brightness at sunset, using an approximate seasonal sunrise/sunset schedule for Central European Time (CET; CEST in summer). The same schedule applies to every device. The clock stays awake at night. The schedule works offline without location access, and turning it off or leaving the app restores normal brightness. The clock itself shows the phone's local time. The app requests no permissions.

## Project

| Path | Contents |
| --- | --- |
| `app/` | Native Android Java source, resources and manifest |
| `gradle/`, `gradlew`, `gradlew.bat` | Gradle wrapper for Android Studio and command-line builds |
| `qa/` | Standalone clock, palette and sun-schedule checks |
| `docs/` | GitHub Pages website; open `docs/index.html` to preview it locally |
| `docs/downloads/` | Original signed APK, app-only source ZIP and checksums |
| [BUILDING.md](BUILDING.md) | Debug builds, testing and signing your own build |
| [PUBLISHING.md](PUBLISHING.md) | Publish with GitHub Desktop, enable Pages and create a release |

**Release:** 1.4 (version code 6) · **Minimum Android:** 6.0 (API 23) · **Application ID:** `com.b.redsegmentclock`

The signed APK is v1.4, build 6. It updates earlier signed installations in place. A locally built debug APK uses a different signing certificate and cannot update the installed original in place. No private signing key is included.
