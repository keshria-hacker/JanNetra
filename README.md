# JanNetra

Report corruption in your community and track the review on Android. JanNetra asks for no name, phone number or email.

> [!WARNING]
> **Use fictional reports and sample photos only.** JanNetra is under development. Published reports and photos are public. Test data can disappear, and anonymity is not guaranteed.

[![Download Android APK](docs/download-android.svg)](https://github.com/keshria-hacker/JanNetra/actions/runs/51835385755/artifacts/17867747729)

**Android 8.0+** · Test build 0.4.1 · 14.1 MB APK · GitHub sign-in required

## Install on your phone

1. Sign in to GitHub in your browser and tap [Download Android APK](https://github.com/keshria-hacker/JanNetra/actions/runs/51835385755/artifacts/17867747729). The APK downloads directly.
2. Open `JanNetra-Android-Test.apk` in **Downloads** and tap **Install**. If Android asks, allow installs from that browser or file manager. You can switch the permission off afterward.
3. Open **JanNetra**. Choose a city or tap **Skip for now**, then tap **Start**.

GitHub sign-in is only for the download. JanNetra connects to the Render test server over Wi-Fi or mobile data. No QR code or computer is needed.

**Already installed?** Keep your existing app if Android reports a signing conflict. Uninstalling or clearing storage can permanently remove access to your account.

<details>
<summary>Verify the download or find a newer build</summary>

This is a debug-signed test APK. Its [GitHub build](https://github.com/keshria-hacker/JanNetra/actions/runs/51835385755) recorded this SHA-256 checksum for the file linked above.

```text
08dfb37151537ec574fa24f3b37a55f5eb5ef8b478dbba883e6746147e9eca5d
```

GitHub schedules this test download to expire on March 25, 2027. If the link stops working, open [builds from main](https://github.com/keshria-hacker/JanNetra/actions/workflows/build.yml?query=branch%3Amain), select a successful build and tap **JanNetra-Android-Test.apk** under **Artifacts**. Each build has its own checksum and may use a different signing key.

</details>

## Send a test report

1. Tap **Report**. Choose a category and city, then describe a fictional incident in 20–500 characters.
2. To include a sample photo, tap **Add a photo**. Choose **Cover private details**, drag over faces or number plates and tap **Apply to upload copy**. The original stays unchanged on your phone.
3. Tap **Review before sending**. A moderator can publish your full text and photo. Check both, then tap **Send report**.

The server returns a report number when it accepts your submission. Look for that number in **You → My reports** or **Alerts**. Only a moderator can publish the report. If the connection drops before you see a number, check **My reports** before sending again.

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

**Is the app connected to Render?** Open **You → Server connection**. The test build should show `jannetra-test.onrender.com`. Tap **Check connection** or **Try again**. The free server may take a minute to wake up. You can also open the [server health check](https://jannetra-test.onrender.com/health) in your browser.

**The server no longer recognizes my account.** Tap **Try again** first. Starting a new account discards local access to the old account, saved items and your draft. Old reports can remain on the server.

**How do I update?** Open **You → App updates → Check GitHub for updates**. When a compatible [GitHub release](https://github.com/keshria-hacker/JanNetra/releases) is available, tap **Update** and confirm in Android. GitHub sees your IP address during checks and downloads.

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

Render hosts the Node.js API and moderation panel. Check the active branch in the Render dashboard before deploying. The [Blueprint](render.yaml) specifies `development`.

Back up SQLite data and uploads before changing Render settings or redeploying. PostgreSQL and private photo storage require separate configuration. Follow the [cloud setup and recovery guide](docs/CLOUD.md) and test that both data and photos survive a restart and can be restored.

Before accepting real reports, add individual moderator accounts with multi-factor authentication, record review decisions and arrange independent privacy and security reviews. Test on physical devices and slow connections. Publish clear policies for retention, corrections, takedowns and abuse reports.

</details>

### Private web form

The separate [Flask web form](docs/WEB_FORM.md) accepts text only. It uses its own database and offline review process. Approved reports appear as summaries on the website.

[API reference](docs/SERVER_SPEC.md) · [Android release guide](docs/CLOUD.md#notify-android-testers-of-an-update) · [MIT license](LICENSE)
