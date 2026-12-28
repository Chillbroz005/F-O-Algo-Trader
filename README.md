# F/O Algo Trader

Native Android trading application built with Kotlin, Jetpack Compose, Room, and Angel One SmartAPI.

## Trading workflow

1. Connect Angel One in **Settings**. API keys, PIN, and TOTP are masked; stored credentials use encrypted preferences.
2. In **Setup**, choose the market and enter the exact broker trading symbol, including expiry, plus its broker lot size. Verify the symbol and quote. The app does not invent a derivative token from an index token or a sample strike.
3. Select a risk preset with enough allowed exposure for at least one whole lot. For example, the default starter preset may intentionally block an expensive contract. A blocked lot is not forced through.
4. In **Criteria**, select strategies and inspect each BUY/SELL requirement alongside its actual value and MATCH/WAIT status. Optional RSI thresholds are applied only when the RSI filter is enabled; otherwise RSI is informational. Criteria use completed broker candles and real EMA/RSI calculations, with no chart or generated sample signals.
5. The app is **Live-only**. There is no Paper/Live switch or simulated entry path. Arm broker orders inside **Criteria**, then enable automatic entry or use the manual BUY/SELL buttons in Setup. BUY/SELL applies to the exact selected contract; it does not choose a CE/PE or expiry for you. Disarming blocks new broker entries.

The active app checks conditions every 30 seconds while in the foreground. Only Live records count toward the daily entry limit; legacy simulated records are retained in storage and excluded from the current workflow. Entries wait for fresh data, a verified contract, a matching strategy, whole-lot sizing, and applicable funds checks. Duplicate automatic entries for a strategy and candle are suppressed, including previously recorded entries after restart. Every accepted entry uses the broker order API.

Stop-loss and target fields are journal values, not broker stop orders. Manage Live exits in the broker application. Broker order acceptance is not proof of a fill; check execution in the broker application. Real orders are not placed as part of build or regression tests.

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
