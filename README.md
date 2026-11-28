# ICF Music — Offline Local Android Music Player

**ICF Music** (`com.icfmusic.player`) is a 100% offline native Android music player built with **Kotlin**, **Jetpack Compose (Material 3)**, **AndroidX Media3 ExoPlayer & MediaSessionService**, **Room Database**, and **Jetpack DataStore**.

## Key Features

- **100% Offline & Private (ICF Music)**: Zero `INTERNET` permission, zero ads, zero login, zero cloud uploads. Works completely in Airplane Mode with pure local device playback.
- **5-Tab Bottom Navigation & Docked Mini-Player**: Fixed 5-tab navigation (**Home**, **Explore**, **Library**, **Downloads**, **Profile**) with a purple active pill indicator, always-visible labels, Android gesture-bar inset safety, and a dark purple-obsidian persistent mini-player docked directly above the bar with top-border progress, artwork, Play/Pause, and Next controls.
- **Automatic Local Music Scanner**: Uses Android `MediaStore` (including Genre metadata on Android 11+) + live `ContentObserver` auto-refresh with deduplication. Supports `MP3`, `M4A`, `AAC`, `WAV`, `FLAC`, `OGG`, `OPUS`, and `WMA` (when supported by device codecs).
- **Unified Dark Purple & Lavender Theme**: Pure black OLED canvas, deep purple surfaces, luminous lavender highlights, plus Dark Mode toggle and selectable accent presets (Royal Purple, Electric Blue, Cyan Pulse, Emerald Wave) and local bundled typography (`Outfit`, `Plus Jakarta Sans`, `JetBrains Mono`).
- **Full-Screen Music Player**: Large album artwork with graceful default ICF Music artwork fallback, seekbar, shuffle, repeat (Off / All / One), volume slider synced with `STREAM_MUSIC`, Play Next, Add to Queue, and interactive queue reordering.
- **Background Playback & Media Controls**: Powered by `MediaSessionService` foreground playback service (`foregroundServiceType="mediaPlayback"`), Android MediaStyle notifications, lock screen controls, Bluetooth & wired headphone controls, audio focus, and becoming-noisy auto-pause.
- **Playlists, Favorites & Local Profile**: Room-backed custom playlists (create, rename, delete, multi-add songs, reorder, remove), permanent Favorites, Recently Played history, offline Downloads folder browsing, and editable local Profile & Settings.

## Architecture

- **MVVM + Repository Pattern**
  - `data/scanner/LocalMusicScanner.kt`: MediaStore audio scanner + auto-refresh observer
  - `data/local/`: Room `IcfMusicDatabase` (`FavoriteDao`, `PlaylistDao`, `PlayHistoryDao`) & `AppPreferencesStore` (DataStore)
  - `data/MusicRepository.kt`: Library coordination, sorting, grouping, and instant search
  - `playback/IcfMusicPlaybackService.kt` & `playback/MusicPlayerController.kt`: Media3 ExoPlayer & MediaSessionService background playback engine
  - `viewmodel/MusicViewModel.kt`: Unidirectional `StateFlow` UI state management
  - `ui/`: Modular Jetpack Compose Material 3 screens, components, and themes

## Building the Debug APK

```bash
gradle :app:assembleDebug
```

Output debug APK path:
```
app/build/outputs/apk/debug/app-debug.apk
```
