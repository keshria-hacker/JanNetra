# JanNetra: start here

    android/   the phone app (Kotlin, Jetpack Compose)
    server/    the backend and moderation page (Node, SQLite)
    docs/      SERVER_SPEC.md (how it works, API, deploy), PROMPTS.md (next tasks)
    demos/     the earlier web demos (open in a browser; sample data only, not connected to the server)
    .github/   builds the APK on GitHub

The Android and Node components share a community feed. The separate private web reporting service has its own setup in README.md. Use fictional reports during development.

## Windows quick start

1. Extract the entire project to a private, writable folder. Double-click **Start-JanNetra.bat** in the project root. Keep it next to the server folder.
2. If Node.js 22+ or npm is missing, the launcher tries to install Node LTS through WinGet. Follow any Windows prompts. If WinGet is unavailable, install Node LTS from nodejs.org and reopen the launcher.
3. The first run installs dependencies, creates server/.env with separate random secrets, initializes SQLite and checks the API and moderation queue. Later runs reuse the database and keys. Exact template placeholders in an existing .env are replaced.
4. The admin panel opens in your browser. Open server/.env in Notepad and copy only the value after ADMIN_KEY= into the sign-in field. Never share this file. Keep the console open and press Ctrl+C to stop.

This starts the community API and moderation panel on loopback only, ignoring HOST and TRUST_PROXY. The default admin address is http://127.0.0.1:8787/admin. If you change PORT, update the Android API URL too. The separate Flask service has its own instructions in README.md.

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

## Path C: get an APK without installing Android Studio
1. Create a **private** repository on GitHub.
2. Upload the whole folder, including the hidden `.github` folder. With git:

       git init
       git add .
       git update-index --chmod=+x android/gradlew
       git commit -m "JanNetra"
       git branch -M main
       git remote add origin https://github.com/YOUR_NAME/jannetra.git
       git push -u origin main

3. Open the repository's **Actions** tab. When the "android" job is green, download `jannetra-debug-apk` at the bottom of the run.
4. Unzip, send `app-debug.apk` to your phone, open it and allow installing from that source.

This APK uses sample data unless `apiBaseUrl` (an https address) is set in gradle.properties before you push.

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
