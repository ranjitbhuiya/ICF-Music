# ICF Music — Offline Local Android Music Player (v1.1.1)

**ICF Music** (`com.icfmusic.player`, **Version 1.1.1**, `versionCode = 3`) is an offline native Android music player built with **Kotlin**, **Jetpack Compose (Material 3)**, **AndroidX Media3 ExoPlayer & MediaSessionService**, **Room Database**, **Jetpack DataStore**, and **ICF Music Quick Share** (powered by Google Play Services **Nearby Connections API**).

## Release Highlights — v1.1.1 (`versionCode = 3`)

- **Custom Profile Photo (DP)**: Tap the circular avatar on the Profile screen to view, upload from Gallery (via zero-permission Android Photo Picker supporting JPG, JPEG, PNG, WebP), capture with the native camera (requesting `CAMERA` permission only when needed), crop and reposition inside a circular frame, save privately inside app-private storage, or remove to restore the default initial avatar—100% offline with DataStore persistence across app restarts.
- **ICF Music Quick Share**: Direct encrypted device-to-device file sharing launched from the clickable **ICF Music • OFFLINE v1.1.1** card on the Profile screen.
  - Supports **Music / Audio**, **Photos**, **Videos**, **Documents**, and **Other Files** via Android Photo Picker and Storage Access Framework (zero broad storage permissions).
  - Uses Google Play Services **Nearby Connections API** (`play-services-nearby`, `P2P_POINT_TO_POINT`) with offline QR session card, 4-digit PIN verification, and explicit receiver approval before any file is saved.
  - Protects against accidental overwriting with **Keep Both / Replace / Skip** choices for duplicate filenames.
  - Organizes received files into `Internal Storage/Download/ICF Music/` (`Music`, `Photos`, `Videos`, `Documents`, `Other Files`), refreshes the local ICF Music library when new songs arrive, and logs transfers in local Room **Transfer History**.
- **100% Offline & Private**: Zero `INTERNET` permission, zero ads, zero login, zero cloud servers, and zero Firebase.
- **5-Tab Bottom Navigation & Docked Mini-Player**: Fixed 5-tab navigation (**Home**, **Explore**, **Library**, **Downloads**, **Profile**) with a dark purple persistent mini-player directly above the navigation bar.
- **Automatic Local Music Scanner & Media3 Playback**: Scans `MP3`, `M4A`, `AAC`, `WAV`, `FLAC`, `OGG`, `OPUS`, and `WMA` via Android `MediaStore` with foreground `MediaSessionService` background playback, lock screen & Bluetooth controls, playlists, favorites, and play history.

## Building the Debug APK

```bash
gradle :app:assembleDebug
```

Output debug APK paths:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/src/ICFMusic-debug.apk`
