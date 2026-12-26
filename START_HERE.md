# Set up JanNetra for testing

**Just want the app?** [Install the Android test APK](README.md#install-on-your-phone) and [try a fictional report](docs/ANDROID.md#try-a-complete-report). No developer tools, QR code or computer are required for that path.

These instructions describe the 0.5.0 source on [main](https://github.com/keshria-hacker/JanNetra/tree/main). Start with a clean checkout or extract the entire archive to a private, writable directory. Keep secrets out of source control. Use fictional reports and sample photos throughout.

## Choose a setup

| Goal | What to run |
| --- | --- |
| Explore Android with examples | [Build with bundled data](#build-the-android-app). No server required. |
| Test reporting and moderation together | [Run the community server](#run-the-community-server), then build for an emulator or USB device. |
| Test from different networks | Use the [configured test APK](README.md#install-on-your-phone) or [prepare a separate Render service](docs/CLOUD.md#match-the-server-to-the-app). |
| Try the text-only website | Follow the [Flask guide](docs/WEB_FORM.md). It uses a separate database and review process. |

The earlier pages in [demos](demos/) are standalone examples. They do not connect to the community API.

## Run the community server

### Windows launcher

1. Double-click [Start-JanNetra.bat](Start-JanNetra.bat) in the project root. Leave the server folder next to it. The first run needs internet access. If Node.js or npm is missing, the launcher tries WinGet. If needed, install [Node.js 24](https://nodejs.org/) and reopen the launcher.
2. The launcher installs dependencies, prepares `server/.env`, starts the API on this computer and checks the moderation queue. It generates separate secrets for a fresh file and replaces exact template placeholders. Later runs reuse the settings.
3. In the browser, sign in with only the value of `ADMIN_KEY` from your local `server/.env`. Never share that file. Keep the console open. Press **Ctrl+C** to stop.

The launcher binds to loopback and ignores `HOST` and `TRUST_PROXY`. The default data store is local SQLite. Use a fresh local checkout without hosted credentials for isolated testing.

### Terminal on macOS or Linux

Use Node.js 24 with npm. The server requires Node.js 22 or newer. From the repository root, run these commands once for a fresh local setup.

```sh
cd server
npm ci
npm test
umask 077
test -e .env || cp .env.example .env
```

Edit `.env` locally. Set `JWT_SECRET` and `ADMIN_KEY` to **different** random values of at least 24 characters. Generate one value at a time in a private terminal with the following command. Run it twice and keep each result private.

```sh
node -e "console.log(require('node:crypto').randomBytes(32).toString('base64url'))"
```

Leave `HOST=127.0.0.1` and `REVIEW_FIRST=1`. In `server/`, run `npm start`. On subsequent starts, reuse the same file and keys. Stop with **Ctrl+C**.

### Check the local server

Open [local health](http://127.0.0.1:8787/health) on the computer. Look for `"ok":true`. The [local catalog](http://127.0.0.1:8787/v1/places) should list regions and currencies. Open the [local moderator panel](http://127.0.0.1:8787/admin) with the local admin key. The public test APK will still talk to Render. Build a local APK below to use this server.

## Build the Android app

Install Android Studio, SDK 36 and JDK 17 or 21. Open [android/](android/) as the project. Let Gradle sync, then choose an emulator or a phone running Android 8 or later. For terminal builds, start in `android/`. On Windows replace `bash gradlew` with `.\gradlew.bat` in PowerShell.

The server address is built into the APK. A set `JANNETRA_TEST_URL` overrides `apiBaseUrl`. Unset it before using a local build.

| Target | Run one command |
| --- | --- |
| Bundled examples | `bash gradlew :app:assembleDebug -PapiBaseUrl=` |
| Local API from the standard Android emulator | `bash gradlew :app:assembleDebug -PapiBaseUrl=http://10.0.2.2:8787/` |
| Local API from a phone over USB | `bash gradlew :app:assembleDebug -PapiBaseUrl=http://127.0.0.1:8787/` |
| Default Render test host | `bash gradlew :app:assembleDebug` |

For USB, enable debugging on a trusted test device, approve only your own computer and run `adb reverse tcp:8787 tcp:8787` after connecting. Repeat after reconnection. Find `adb` in the SDK's platform-tools. Disable debugging when finished.

Install the generated `android/app/build/outputs/apk/debug/app-debug.apk` on the test device. With one connected device you can run `adb install -r app/build/outputs/apk/debug/app-debug.apk` from `android/`. Android Studio's Run action uses the project's configured address unless you also change [gradle.properties](android/gradle.properties) locally and sync. Rebuild after changing targets.

**Protect existing accounts.** The Render test package is `app.jannetra.cloudtest`. Other builds use `app.jannetra`. Use separate emulator profiles when changing servers under one package ID. An incompatible signer can block installation. Clearing data or uninstalling may permanently lose account access.

### Build for a different Render test service

Use only a service you control. Check [cloud setup](docs/CLOUD.md) first. On Windows, double-click [Build-Cloud-Test.bat](Build-Cloud-Test.bat) and enter only the public HTTPS URL. The script checks the test health response and writes `JanNetra-Cloud-Test.apk` to the project root.

On macOS or Linux, replace the sample hostname with your own lowercase Render hostname and run from `android/`.

```sh
JANNETRA_TEST_URL=https://your-service.onrender.com bash gradlew :app:assembleDebug
```

Cloud test builds use HTTPS. Plain HTTP is for local debug testing only. No admin key or hosting credential belongs in an APK.

## Verify the complete flow

1. Submit a [fictional report](docs/ANDROID.md#try-a-complete-report) from the app pointing to your own server.
2. Record the number. Confirm another test account cannot see the pending report or its photo.
3. Use the [moderator walkthrough](docs/COMMUNITY.md#moderator-walkthrough) on the **same server**. Review the sample and publish it. Refresh the second account's feed.
4. Withdraw the sample from the first account. Refresh the second account and confirm the report and photo are no longer available.

## Troubleshooting

| Symptom | Next check |
| --- | --- |
| Gradle sync or SDK error | Open the Android folder, select a supported JDK and install SDK 36. Check `ANDROID_HOME` for terminal builds. |
| Native SQLite dependency fails | Verify Node.js 24 and npm, then run `npm ci` in the server folder. |
| Port already in use | Choose a free `PORT` in the local environment file and update the app URL and USB forwarding to match. |
| No connection | Check local health, the build target and any USB forwarding. The default cloud APK cannot reach a laptop server by joining the same Wi-Fi. |
| The app feels slow | Compare a local sample build with the cloud test. For HTTPS performance testing, the minified `perf` variant uses a debug key. Never publish it. |
| Need to test updates | Read the [release guide](docs/CLOUD.md#notify-android-testers-of-an-update). GitHub Actions artifacts may use different signing keys. |

[Developer checks](CONTRIBUTING.md#checks-by-component) · [Server settings](docs/SERVER_SPEC.md) · [Public launch requirements](docs/COMMUNITY.md#public-launch-blockers)
