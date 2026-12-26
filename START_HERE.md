# JanNetra: start here

    android/   the phone app (Kotlin, Jetpack Compose)
    server/    the backend and moderation page (Node, SQLite)
    docs/      SERVER_SPEC.md (how it works, API, deploy), PROMPTS.md (next tasks)
    demos/     the earlier web demos (open in a browser; sample data only, not connected to the server)
    .github/   builds the APK on GitHub

The Android and Node components share a community feed. The private web form has its own [setup guide](docs/WEB_FORM.md). Use fictional reports during development.

## Free cloud test for Android

The development build uses `https://jannetra-test.onrender.com` by default. Check [server health](https://jannetra-test.onrender.com/health) before testing. For this existing service, skip provisioning and build with `gradlew.bat :app:assembleDebug` from the android folder. Use the instructions below for a different Render service.

This setup targets the Render Free web service plan. Check the [current limits](https://render.com/docs/free) and confirm the dashboard shows $0 before deploying. If Free is unavailable, stop. Do not enable a paid plan, persistent disk, paid add-ons or billable overages. The service can sleep, hit quotas or lose all accounts, reports and photos on restart or redeploy. The provider can see traffic metadata. Use only fictional data and a small trusted group of testers. This deployment exposes the admin login on the internet with a shared secret and is unsuitable for real reports.

### Project owner

1. In the [Render dashboard](https://dashboard.render.com/), select New → Blueprint. Connect the JanNetra repository, select the **development** branch for the blueprint and choose the root `render.yaml`. Check that the preview creates one **Free** web service. The configuration generates separate admin and JWT secrets.
2. After deployment, copy the HTTPS **service URL** ending in `.onrender.com`. Visit its `/health` path and confirm the response has `ok` set to true and `service` set to `jannetra-test`. The first request after sleep may be slow.
3. On Windows, download the development branch and extract it. Install Android Studio with SDK 36 and a JDK 17 or 21. Double-click `Build-Cloud-Test.bat` and paste just the HTTPS service URL. The script checks the server and builds `JanNetra-Cloud-Test.apk` in the project root. On Linux or macOS, from `android/`, run `JANNETRA_TEST_URL=https://YOUR-SERVICE.onrender.com bash gradlew :app:assembleDebug` with your actual lowercase hostname. The APK is under `app/build/outputs/apk/debug/`.
4. Share that test APK privately. For local emulator testing, override the URL with `-PapiBaseUrl=http://10.0.2.2:8787/`. A cloud test build displays a test warning and installs separately. Rebuild when changing service URLs. Clear the cloud test app's data before switching hosts because stored credentials are bound to the original URL.
5. Visit `/admin` on your service and use the generated ADMIN_KEY from its Environment settings. Keep both secrets private. Only the public URL belongs in the APK. Remove the test service when finished.

### Testers

Install the cloud test APK, open the app, and allow time for the service to wake. No QR scan, local server or network settings are needed. Try a fictional report on mobile data, publish it from the moderation panel, and refresh the feed on another device. This setup hosts the Android API and admin panel only.

## Windows quick start

1. Extract the entire project to a private, writable folder. Double-click **Start-JanNetra.bat** in the project root. Keep it next to the server folder.
2. If Node.js 22+ or npm is missing, the launcher tries to install Node LTS through WinGet. Follow any Windows prompts. If WinGet is unavailable, install Node LTS from nodejs.org and reopen the launcher.
3. The first run installs dependencies, creates server/.env with separate random secrets, initializes SQLite and checks the API and moderation queue. Later runs reuse the database and keys. Exact template placeholders in an existing .env are replaced.
4. The admin panel opens in your browser. Open server/.env in Notepad and copy only the value after ADMIN_KEY= into the sign-in field. Never share this file. Keep the console open and press Ctrl+C to stop.

This starts the community API and moderation panel on loopback only, ignoring HOST and TRUST_PROXY. The default admin address is http://127.0.0.1:8787/admin. If you change PORT, update the Android API URL too. The separate Flask service has [its own instructions](docs/WEB_FORM.md).

## Path A: see the app with sample data (no server)
1. For sample data, clear the apiBaseUrl value in android/gradle.properties locally or build with `bash gradlew assembleDebug -PapiBaseUrl=`. Install Android Studio from developer.android.com/studio and accept the SDK downloads.
2. File > Open > choose the **android** folder (not the top folder). Wait for "Gradle sync finished". The first time takes several minutes.
3. If it offers to upgrade the Android Gradle plugin, say no until the app has built once.
4. Make a phone: Device Manager > Create device > any Pixel > a recent system image. Or plug in your own phone (below).
5. Press the green Run button.

Your own phone: Settings > About phone > tap "Build number" 7 times. Then Developer options > USB debugging on. Plug in and tap Allow.

## Path B: connect it to your server
1. Install Node.js 22 LTS from nodejs.org.
2. Open a terminal in the **server** folder.

       npm ci
       cp .env.example .env        (Windows: copy .env.example .env)
       npm test
       # Set ADMIN_KEY and JWT_SECRET in .env before starting. Use distinct random values.
       npm start

   You should see "JanNetra server on port 8787". Keep this window open. Placeholder keys do not enable moderation. Keep the server on loopback.
3. Tell the app where the server is. In `android/gradle.properties` set the existing apiBaseUrl line:
   - Emulator: `apiBaseUrl=http://10.0.2.2:8787/`
   - Phone on USB: `apiBaseUrl=http://127.0.0.1:8787/` and run `adb reverse tcp:8787 tcp:8787` (again after each replug).
     adb is in the Android SDK folder under platform-tools.
4. In Android Studio press "Sync Now", then Run.
5. Post a report in the app, then open http://localhost:8787/admin on your computer, enter ADMIN_KEY and open the queue. Check the content, select Verified, then press Publish and confirm. Saving status alone keeps the submission private.
   Pull down on the app's feed: the status changes. That is the whole loop working.

Plain http works only in debug builds. A release build needs an https server (docs/SERVER_SPEC.md, section 9).

## Path C · Download a test APK from GitHub

1. Sign in to GitHub on your phone and follow the [Android installation steps](README.md#install-on-your-phone). The download link opens the APK directly.
2. If the link has expired, open **Actions**, choose a successful build and select **JanNetra-Android-Test.apk** under **Artifacts**. Older builds may contain `app-debug.apk` inside a ZIP.
3. Open the APK in Downloads and confirm the installation in Android. If a signing conflict blocks an update, keep the existing installation. Uninstalling can permanently remove your account credentials.
4. In **You → Server connection**, check that the host matches `apiBaseUrl` in [gradle.properties](android/gradle.properties). The default test build connects to Render.

The workflow runs unit tests and verifies the APK signature before uploading. Its build summary includes the SHA-256 checksum. GitHub Actions builds use temporary debug signing keys. See the [release guide](docs/CLOUD.md#notify-android-testers-of-an-update) before distributing a permanent build.

## Command line build (if you have the Android SDK and JDK 17)
    cd android
    ./gradlew assembleDebug          (Windows: gradlew.bat assembleDebug)
The APK is in app/build/outputs/apk/debug/.

## Feels slow?
Debug builds of Compose apps are slow. In Android Studio open Build Variants and choose **perf**, then Run.

## If something breaks
| What you see | What to do |
|---|---|
| Red errors in Gradle sync | Check you opened the android folder. File > Settings > Build Tools > Gradle: use JDK 17 or newer. |
| "SDK location not found" | Open the project once in Android Studio, or set ANDROID_HOME. |
| Kotlin compile error | Copy the first error with its file and line into an AI tool, with that file, and ask for the smallest fix. |
| App shows "No connection" | Is the server window still open? Right address for emulator or phone? Did you sync after editing gradle.properties? |
| `npm start` says .env not found | Make the .env file (step 2). |
| npm ci fails on better-sqlite3 | Use Node 22 LTS, then delete node_modules and run npm ci again. |
| Port 8787 in use | Set PORT=8790 in .env and use the same number in apiBaseUrl. |
| Cannot take screenshots | That is the privacy setting. You tab > turn off "Block screenshots". |

## Before real users
Test on 2 or 3 real phones, deploy with https, read the legal checklist (docs/SERVER_SPEC.md, section 10), and name who moderates and how fast.

## Not built yet
Face and number plate blur, push notifications, live video, account recovery, search across all old reports on the server.
