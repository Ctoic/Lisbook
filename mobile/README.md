# Lisbook for Android — 1.0.0-rc.33

Development candidate; Android 8.0+ (API 26), target API 35. No iOS build.

## Architecture and features

Native Home, Library, Discover and audio player use local storage, a SQLite index, MediaPlayer/MediaSession foreground service, and app-scoped playback broadcasts protected by a signature permission. The bundled WebView provides the shared PDF/EPUB reader. No general-purpose JavaScript native bridge or broad filesystem permission.

- Select managed or referenced folders using Android's Storage Access Framework (SAF). Persist authorized grants; rescan and filter indexed items; unlink without deleting source files. SD-card and provider compatibility varies.
- Native audio supports background playback, resume, audio focus, noisy-headphone pause, notification and lock-screen controls, previous/next downloaded chapter and 15s/30s seek.
- Optional LibriVox catalogue uses HTTPS, validated source URLs and bounded MP3 downloads. Downloaded files are app-private and removed on uninstall. Internet permission is required for optional online features.
- Open linked PDF/EPUB internally using an ID-scoped reader endpoint for authorized roots (32 MiB PDF / 64 MiB EPUB). Unsupported files may need an external viewer; no arbitrary network navigation in the bundled reader.
- Portrait uses bottom navigation. Landscape rail requires >=720dp width, >=400dp height and width > height. Application-owned dialogs and choices are styled; OS file and permission pickers remain native. No guarantee of desktop-identical layout.

## Build a test APK

Use JDK 17, Gradle 8.9, Android SDK platform 35 and build tools 35.0.0, plus Node.js/npm. From repository root:

```sh
npm ci --prefix desktop --ignore-scripts --omit=optional
node scripts/build_web.cjs
mkdir -p mobile/app/src/main/assets/web
cp -r web-dist/. mobile/app/src/main/assets/web/
gradle -p mobile --no-daemon assembleDebug
```

Output: mobile/app/build/outputs/apk/debug/app-debug.apk. CI provides a versioned APK, SHA256SUMS.txt and BUILD-INFO.txt. The debug signing key is not for public updates.

## Acceptance and signing

[Web and Android CI](../.github/workflows/web-mobile.yml) builds the APK and runs Android 15 emulator playback/persistence tests. Physical tests must cover phone/tablet orientations, SAF/SD card, screen lock, background audio, updates without loss of data, and offline reader annotations. The latest stable release is not yet approved.

Release-signing workflow is manually dispatched on main. Configure protected GitHub environment secrets LISBOOK_KEYSTORE_BASE64, LISBOOK_STORE_PASSWORD, LISBOOK_KEY_ALIAS and LISBOOK_KEY_PASSWORD outside chat. Keep the original keystore securely offline; never publish it.

See [user guide](../docs/user-guide.md), [content discovery history](../docs/content-discovery.md) and [release gates](../docs/phase-06-adaptive-premium-experience.md).

## Update discovery (Phase 08)
Settings shows the installed version, checks the fixed public GitHub stable-release endpoint, and opens the official releases page on request. Automatic checks on settings opening are opt-in. The explicit update action requests install-from-this-source permission, stages a bounded APK in private cache, checks SHA-256, versionCode, package name and signing certificate against the installed app, then hands off to Android for user approval. No silent installation; production signing and real upgrade acceptance are pending. See [update management](../docs/phase-08-update-management.md).
