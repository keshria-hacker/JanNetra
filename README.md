# JanNetra

Report corruption in your community and track the review on Android. JanNetra asks for no name, phone number or email.

> [!WARNING]
> **Use fictional reports and sample photos only.** JanNetra is under development. Published reports and photos are public. Test data can disappear, and anonymity is not guaranteed.

[![Download Android APK](docs/download-android.svg)](https://github.com/keshria-hacker/JanNetra/actions/runs/51831128986/artifacts/17866576052)

**Android 8.0+** · Test build 0.4.0 · 13 MB ZIP · GitHub sign-in required

## Install on your phone

1. Sign in to GitHub in your phone’s browser and tap [Download Android APK](https://github.com/keshria-hacker/JanNetra/actions/runs/51831128986/artifacts/17866576052).
2. Open **Files → Downloads** and extract `jannetra-debug-apk.zip`.
3. Tap `app-debug.apk` and choose **Install**. If Android asks for permission, allow the file manager to install this APK. You can turn that permission off afterward.
4. Open **JanNetra**. Choose a city or tap **Skip for now**, then tap **Start**.

The app connects to the Render test server over Wi-Fi or mobile data. No QR code or computer is needed. GitHub sign-in is only for the download.

**Download expired?** Open [builds from main](https://github.com/keshria-hacker/JanNetra/actions/workflows/build.yml?query=branch%3Amain), choose a successful build and tap **jannetra-debug-apk** under **Artifacts**.

## Send a test report

1. Tap **Report**. Choose a category and city, then describe a fictional incident in 20–500 characters.
2. To include a sample photo, tap **Add a photo**. Choose **Cover private details**, drag over faces or number plates and tap **Apply to upload copy**. The original stays unchanged on your phone.
3. Tap **Review before sending**. A moderator can publish your full text and photo. Check both, then tap **Send report**.

Your submission stays out of the public feed until a moderator publishes it. Open **You → My reports** to see your last 50 submissions. Match the report number to messages in **Alerts**.

To remove a report, tap **Withdraw** and confirm. This removes the report and discussion and schedules the photo for deletion. People may still have copies they saved earlier.

## Find your way around

| Tab | What you can do |
| --- | --- |
| **Feed** | Search public reports, filter by city or category and save reports. |
| **Explore** | Check public report counts by city, category and office. |
| **Report** | Write a report, prepare a photo and review both before sending. |
| **Alerts** | See review decisions and replies. |
| **You** | Track reports, find saved items, follow cities and change privacy or display settings. |

## Privacy

- JanNetra suggests a new public name for each report and leaves comments off by default. The service can still link activity to your account.
- Leave out names, addresses, phone numbers and identifying details. The app removes photo metadata, but people can still recognize what’s in the picture.
- Tap **Hide** to cover the app with a notes screen. Tap the **Notes** title three times to return. You can also block screenshots under **You → Screen privacy**.

## Help and updates

**The app says “No connection.”** Open the [server health check](https://jannetra-test.onrender.com/health) on the same phone. The free Render service may take a minute to wake up. When you see `"ok":true`, return to JanNetra and tap **Try again**.

**How do I update?** Open **You → App updates → Check GitHub for updates**. When a compatible [GitHub release](https://github.com/keshria-hacker/JanNetra/releases) is available, tap **Update** and confirm in Android. GitHub sees your IP address during checks and downloads.

**Android won’t install an update.** Keep the installed app and its data. Test builds can use different signing keys, which can block an update. Uninstalling or clearing storage may permanently remove access to your account.

## For moderators and developers

<details>
<summary>Review a report</summary>

Open the [moderation panel](https://jannetra-test.onrender.com/admin) on a trusted device. Authorized maintainers can find `ADMIN_KEY` in the Render service’s **Environment** settings. Keep this key and `JWT_SECRET` private.

Find the report by number in the selected view. Check the text and open any photo before choosing **Publish**. **Save details** updates the review without changing visibility. Lock the panel when finished. It also locks after ten minutes of inactivity.

</details>

<details>
<summary>Build the app or run a local server</summary>

See the [setup guide](START_HERE.md) for Android Studio, Windows and local testing.

| Task | Steps |
| --- | --- |
| Build the Android test APK | Use JDK 17 or 21 and Android SDK 36. In [android/](android/), run `gradlew.bat :app:assembleDebug` on Windows or `bash gradlew :app:assembleDebug` on macOS or Linux. |
| Use another Render server | On Windows, run [Build-Cloud-Test.bat](Build-Cloud-Test.bat) and enter its public HTTPS URL. |
| Start the local API on Windows | Run [Start-JanNetra.bat](Start-JanNetra.bat). The default port is 8787. |
| Connect an emulator to the local API | In `android/`, run `bash gradlew :app:assembleDebug -PapiBaseUrl=http://10.0.2.2:8787/`. |
| Try sample data offline | In `android/`, run `bash gradlew :app:assembleDebug -PapiBaseUrl=`. |
| Test the API | With Node.js 24, run `npm ci` and then `npm test` in [server/](server/). |

The debug APK is in `android/app/build/outputs/apk/debug/`. The [Android server address](android/gradle.properties) is built into the app.

</details>

<details>
<summary>Hosting, backups and public launch</summary>

Render hosts the Node.js API and moderation panel. Check the active branch in the Render dashboard before deploying. The [Blueprint](render.yaml) specifies `development`. The Android 0.4.0 source is on `main`.

Back up SQLite data and uploads before changing Render settings or redeploying. PostgreSQL and private photo storage require separate configuration. Follow the [cloud setup and recovery guide](docs/CLOUD.md) and test that both data and photos survive a restart and can be restored.

Before accepting real reports, add individual moderator accounts with multi-factor authentication, record review decisions and arrange independent privacy and security reviews. Test on physical devices and slow connections. Publish clear policies for retention, corrections, takedowns and abuse reports.

</details>

### Private web form

The separate [Flask web form](docs/WEB_FORM.md) accepts text only. It uses its own database and offline review process. Approved reports appear as summaries on the website.

[API reference](docs/SERVER_SPEC.md) · [Android release guide](docs/CLOUD.md#notify-android-testers-of-an-update) · [MIT license](LICENSE)
