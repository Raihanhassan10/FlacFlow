# FlacFlow 1.0

A native Android app project for discovering, streaming and downloading available FLAC recordings. No account or API key is required. The interface uses a dark theme, search, source and license links, a player with seek and pause, and an offline library with export and delete.

## Build an installable APK

This archive contains source code, not an APK. The environment in which it was created lacked the Android SDK and Gradle and could not download them. Java syntax and XML structure were checked, but compilation, installation and live playback were not tested.

### Option A: Android Studio

1. Extract the ZIP. Open the `FlacFlow` folder as a project in Android Studio.
2. Install Android SDK Platform 35 and Build Tools 35.0.0 via SDK Manager. Use JDK 17 and Gradle 8.9 (Android Gradle Plugin 8.7.3). If Studio requests a local Gradle distribution, install Gradle 8.9 and point Studio at it, or use Option B.
3. Allow Gradle sync and dependency downloads.
4. Choose **Build > Build Bundle(s) / APK(s) > Build APK(s)** (the exact menu wording may vary by Studio version), or from the project directory run `gradle :app:assembleDebug` with Gradle 8.9 on your PATH.
5. The debug-signed APK is `app/build/outputs/apk/debug/app-debug.apk`. Transfer it to your phone, open it, and allow installs from the trusted app you used to open it if Android prompts you. Requires Android 8.0 or newer.

### Option B: GitHub Actions (no local Android SDK)

Create a repository on GitHub and push the extracted project's contents, including the hidden `.github` directory, to its main branch. The included `.github/workflows/build.yml` automatically configures Java, Android SDK and Gradle and runs `assembleDebug`. You can also start **Actions > Build Android APK > Run workflow**. When a run succeeds, open its summary and download the `FlacFlow-APK` artifact, unzip it, and install `app-debug.apk`. GitHub account, Actions access and internet are needed; no credentials are embedded in this project.

## How to use

- Search a song, artist, or album. Results are Internet Archive audio items indexed as FLAC and carrying supported Creative Commons or public-domain license URLs. Open a release, review its source and license, and select Stream or Download.
- Open a direct HTTPS link to a FLAC file that you have permission to stream and download. A direct URL need not end in `.flac`, but must actually deliver a native FLAC file.
- In Downloads, play the offline copy, export the unchanged file to a folder of your choice, or delete the app's copy. App-private downloads disappear if the app is uninstalled; exported files are independent.

## Scope and limitations

- This app cannot provide every song. It does not connect to commercial catalogs, bypass DRM, use private service APIs, or convert lossy music into lossless music. Commercial catalogs require appropriate licenses and integrations. Internet Archive license metadata is uploader-supplied and not a guarantee of rights; review the linked source and comply with the license.
- Both the streaming probe and downloader check the `fLaC` native file signature. Downloads preserve original bytes (no transcoding), check the reported HTTP length when available, and use temporary files before renaming. The signature is a format sanity check, not proof of source quality, complete audio integrity or original mastering. FLAC with a leading ID3 tag is not supported by this implementation.
- Android's platform decoder handles playback; high-resolution playback and seeking depend on device capabilities and server behavior. Bit-perfect output is not promised.
- Playback pauses when the app is no longer visible. Downloads run while the activity process is alive and are not guaranteed to survive app closure or process termination. No background service, lock-screen controls, queue, playlists, album artwork, or automatic retries are included.
- Only HTTPS sources are accepted; the network permission is the only explicit Android permission. Search queries and requests are sent to Internet Archive or the direct URL provider. There is no analytics or advertising code in this project.

## References

- Android media formats: https://developer.android.com/media/platform/supported-formats
- Internet Archive search: https://archivesupport.zendesk.com/hc/en-us/articles/360018359991-Search-A-Basic-Guide
- Internet Archive metadata: https://archive.org/developers/metadata.html
