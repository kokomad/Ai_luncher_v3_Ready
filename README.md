# Ai luncher — Version 3.0.0

Android launcher prototype built with Kotlin and Jetpack Compose.

## Developer
- **Name:** khader abo salha
- **Email:** mankhader@gmail.com

## Implemented in 3.0.0
- Home screen and app drawer with installed app discovery.
- Local app-name/package search and an on-device app finder assistant (not a cloud LLM).
- Four selectable local gradient themes in a built-in theme gallery.
- Glass-style icon tiles, animated ambient glow, and animated page transitions.
- Horizontal swipe from home to app drawer; double-tap home background to open settings.
- Hide selected apps from the launcher's own app list.
- Optional per-app biometric gate before launching selected apps (device biometric enrollment required).
- Settings for theme, dark mode, grid columns, clock, sample weather card, and app labels.
- Export settings and hidden/locked app lists as JSON through Android's share sheet.
- Developer details in About section.

## Not yet implemented
- Downloadable online theme/icon marketplace and true third-party icon-pack compatibility.
- Live wallpapers and true 3D parallax/rotation effects.
- Configurable gesture editor.
- Notification badges: Android requires a separately enabled notification-listener service and user-granted access.
- Live weather provider and location-aware forecast.
- Rich music widget/media-session controls.
- Import/restore flow for the exported JSON backup.
- Cloud sync/backup.
- Generative AI/remote AI assistant. Current assistant searches installed apps locally only.

## Build
Requirements: Android Studio, JDK 17, Android SDK 35.
Open this folder in Android Studio and sync Gradle. Build with:

```bash
gradle assembleDebug
```

Debug APK output:
`app/build/outputs/apk/debug/app-debug.apk`

## GitHub Actions
The workflow in `.github/workflows/android-build.yml` builds the debug APK on pushes and pull requests.

## Install as default launcher
Install the APK, then go to Android Settings → Apps → Default apps → Home app and select **Ai luncher**.

## Privacy notes
The local app finder does not send app names to a server. The app lock uses Android's biometric prompt. Hidden apps are hidden only inside this launcher; they are not disabled or concealed from Android Settings or other launchers. The weather panel is illustrative only.

## License
MIT — see `LICENSE`.
