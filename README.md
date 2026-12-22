# Akashic Vault

Akashic Vault keeps your 2FA codes, passwords and developer secrets (.env files, Firebase and GitHub configs, Android keystores, API keys and tokens) on your device, encrypted with your master password. Free for Android and Windows.

- Website: [akashic.arkhins.com](https://akashic.arkhins.com)
- Downloads: [akashic.arkhins.com/downloads](https://akashic.arkhins.com/downloads/) or [Releases](https://github.com/Arkhins-0/Akashic-Vault/releases)
- Privacy: [akashic.arkhins.com/privacy](https://akashic.arkhins.com/privacy/)

## What is in this repository

| Folder | What it holds |
|---|---|
| `shared/` | The vault, sync and every service, and the Android screens, in Kotlin Multiplatform with Compose |
| `androidApp/` | The Android app: autofill, the updater, the hourly check |
| `desktopApp/` | The engine of the Windows app: the same Kotlin core, run hidden beside the window |
| `windowsApp/` | The Windows app's window, in C# with WinUI 3 |
| `site/` | The website, plain HTML, CSS and JavaScript, plus the feedback inbox in `site/api/` |

## Build it

You need JDK 17 and the Android SDK. Put the SDK's path in `local.properties` as `sdk.dir=…`. The Windows app also needs the .NET 10 SDK.

| Command | Result |
|---|---|
| `./gradlew :androidApp:assembleDebug` | The alpha app, `androidApp/build/outputs/apk/debug/akashic-debug.apk` |
| `./gradlew :androidApp:assembleBeta` | The beta app |
| `./gradlew :androidApp:assembleRelease` | The main app |
| `./gradlew :desktopApp:createDistributable` | The Windows app's engine, in `desktopApp/build/compose/binaries/main/app/` |
| `dotnet build windowsApp` | The Windows app; it finds the engine built above |
| `dotnet publish windowsApp -c Release -o out` | The Windows app as shipped; the engine's `Akashic Vault` folder goes beside it as `out/engine` |
| `./gradlew :shared:desktopTest` | The tests |

The alpha, beta and main apps install side by side. R8 needs a large heap for the beta and main builds: `-Dorg.gradle.jvmargs=-Xmx2200m`.

Some parts work only with files that are not in this repository:

| File | For | Without it |
|---|---|---|
| `androidApp/google-services.json`, `firebase-web.json` | Accounts and cloud sync through Firebase | The app builds and works on the device alone |
| `github.clientId` in `local.properties` | Signing in to GitHub | The GitHub row says it isn't set up |
| `storeFile`, `storePassword`, `keyAlias`, `keyPassword` in `local.properties` | Signing beta and main builds | They are signed with the debug key |

## Versions

A version is three numbers with the build after a plus sign: `1.0.0+a347d5f`. The letter is the platform (`a` Android, `w` Windows) and the rest is the commit the build was made from. Betas read `1.0.0-beta+a347d5f`.

Releases are tagged `v1.0.0` (main) and `beta-1.0.0` (beta, a pre-release). Each carries the APK, `SHA256SUMS` and `VERSION_CODE`, which the in-app updater reads.

## Feedback

Send it from the app (Help, then Feedback), or open an [issue](https://github.com/Arkhins-0/Akashic-Vault/issues).

## License

GPL-3.0. See [LICENSE](LICENSE).
