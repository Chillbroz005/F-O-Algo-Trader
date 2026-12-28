# F/O Algo Trader

Native Android trading application built with Kotlin, Jetpack Compose, Room, and Angel One SmartAPI.

## Build

Install JDK 17 and Android SDK 36. Set your SDK path in the untracked `local.properties`, then run:

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

On Linux or macOS, use `bash gradlew` instead. Enter broker credentials in the app. API keys and TOTP inputs are masked. Saved credentials use Android encrypted preferences. Local SDKs, build output, credentials, and signing keys are excluded from Git. Broker credentials are never embedded at build time.

## Updates on installed devices

The app checks the latest public GitHub release at `Chillbroz005/F-O-Algo-Trader` when opened. Settings also provides a manual check. A newer release offers a download; after checking the APK package, version, and signing certificate, the app opens Android's installer. The user must allow installs from this app and approve installation. Checks do not run while the app is closed.

Update APK assets must be named `fno-trader-<versionCode>.apk`. Every update needs a higher Android version code and the same signing key as the installed app. Existing installations must receive this updater-enabled build once before they can check for later releases. An installation signed with another key needs a compatible signed build; uninstalling can erase local data.

## Publishing updates

Configure these repository Actions secrets using your existing distribution keystore:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 encoding of the signing keystore |
| `ANDROID_STORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Signing key alias |
| `ANDROID_KEY_PASSWORD` | Signing key password |

Keep signing secrets out of source control. If there is no existing distribution key, create one with Android Studio's Generate Signed App Bundle or APK flow and keep a secure backup.

Run **Actions → Publish Android update → Run workflow** with an increasing version code and a version name such as `1.0.2`. It builds and lints the signed APK, then publishes a GitHub Release. Installed updater-enabled apps discover that release on their next launch. The workflow refuses to publish without signing secrets.

Pushes and pull requests run the Android build and lint workflow. Publishing an update uses the separate manual release workflow.
