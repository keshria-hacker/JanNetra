# JanNetra

JanNetra is an independent Android app for reporting suspected corruption and tracking community review. You can submit a report without giving your name, phone number or email.

JanNetra does not file an official complaint or contact emergency services. If you are in immediate danger, contact local emergency services when safe.

> [!WARNING]
> **Use fictional reports and sample photos only.** JanNetra is under development. Published reports and photos are public. Test data can disappear, and anonymity is not guaranteed.

[![Download Android APK](docs/download-android.svg)](https://github.com/keshria-hacker/JanNetra/actions/runs/51958726809/artifacts/17916611195)

**Android 8.0+** · Test build 0.5.0 · 14.3 MB APK · GitHub sign-in required

## Install on your phone

1. Sign in to GitHub in your browser and tap [Download Android APK](https://github.com/keshria-hacker/JanNetra/actions/runs/51958726809/artifacts/17916611195). The APK downloads directly.
2. Open `JanNetra-Android-Test.apk` in **Downloads** and tap **Install**. If Android asks, allow installs from that browser or file manager. You can switch the permission off afterward.
3. Open **JanNetra**. Choose a default area or tap **Skip for now**, then tap **Start**.

GitHub sign-in is only for the download. JanNetra connects to the Render test server over Wi-Fi or mobile data. No QR code or computer is needed.

**Already installed?** Keep your existing app if Android reports a signing conflict. Uninstalling or clearing storage can permanently remove access to your account.

<details>
<summary>Verify the download or find a newer build</summary>

This is a debug-signed test APK. Its [GitHub build](https://github.com/keshria-hacker/JanNetra/actions/runs/51958726809) recorded this SHA-256 checksum for the file linked above.

```text
00e08b82ba093660c94f47bb65391a8e7c231c52350856893fe239eac1e6e0de
```

GitHub schedules this test download to expire on March 26, 2027. If the link stops working, open [builds from main](https://github.com/keshria-hacker/JanNetra/actions/workflows/build.yml?query=branch%3Amain), select a successful build and tap **JanNetra-Android-Test.apk** under **Artifacts**. Each build has its own checksum and may use a different signing key.

</details>

## Choose what to share

- **Area** — Search for a country or territory by name or two-letter code, such as `FR`. Choose **No specific area** to leave it out. The app does not request GPS access. Change your choice under **You → Default report area**.
- **Money** — Leave the amount blank if it is unknown. Otherwise, check the currency and enter whole units. For example, enter `250` and choose `EUR` for 250 euros.
- **Time** — Choose **Earlier** for an older incident or **Not sure** if you cannot recall when it happened.

**Only seeing Indian cities?** The full list of 249 countries and territories requires both Android and server version 0.5.0. The app keeps the original choices when it cannot load the list. Check **You → Server connection**. The interface is available in English and Hindi.

## Send a test report

1. Tap **Report**. Choose a category and check the area, then describe a fictional incident in 20–500 characters.
2. To include a sample photo, tap **Add a photo**. Choose **Cover private details**, drag over faces or number plates and tap **Apply to upload copy**. The original stays unchanged on your phone.
3. Tap **Review before sending**. A moderator can publish your full text and photo. Wait for the photo preview, check for identifying details, tick the confirmation and tap **Send report**.

**Interrupted?** Return to **Report** or tap **Continue your report** at the top of Feed. The app keeps the draft in memory. Closing the app process can erase it.

The server returns a report number when it accepts your submission. Only a moderator can publish the report. If the connection drops before you see a number, check **My reports** before sending again.

## Track a report

- Tap **My reports** on the receipt or tap a numbered alert. Both open the matching status.
- In **You → My reports**, enter a number like `#42`, area or category. Filter the latest 50 submissions by **Pending**, **Public** or **Hidden**. Older alerts can outlast a report.
- To find a public report, tap an area, category or office in **Explore**, or search **Feed** with words like `Delhi hospital`. Use **Filters** for status, saved items or photos. Searches run on your device. Tap **Load older reports** to search another page.

To remove a report, tap **Withdraw** and confirm. This removes the report and discussion and schedules the photo for deletion. People may still have copies they saved earlier.

### Find older reports and updates

- In **Alerts**, tap **Unread** to filter the latest 50 updates. Tap **Related alerts** to see more updates about the same report. You can mark a single alert, a thread or the entire inbox as read. Read status stays on this device.
- In **You → Saved**, older items may appear as numbers. Tap **Fetch** to check if a report is still public, or **Unsave** to remove the bookmark. You can also enter an exact number like `#42` in an unfiltered feed and tap **Fetch** if it is missing from the loaded results. Fetching sends that number to the server.

### Why was my report hidden?

With Android and server versions 0.4.3 or later, open **You → My reports → Hidden** to see the reviewer’s reason. If you disagree, tap **Request another review** and confirm. Your report stays private while it returns to the queue. You can do this once per report. Check **Pending** for progress.

A second review can still result in publication of the original text and photo. If you included identifying details, consider withdrawing the report instead. JanNetra does not automatically file a complaint with an authority.

## Find your way around

| Tab | What you can do |
| --- | --- |
| **Feed** | Search public reports, filter by area or category and save reports. |
| **Explore** | Check public report counts by area, category and office. |
| **Report** | Write a report, prepare a photo and review both before sending. |
| **Alerts** | Filter unread updates, track reports and read related alerts. |
| **You** | Track reports, find saved items, follow areas and change privacy or display settings. |

## Privacy

- JanNetra suggests a new public name for each report and leaves comments off by default. The service can still link activity to your account.
- Tap **Mask detected details** while writing a report or comment to cover possible phone numbers, IDs or email addresses. Check the result before posting. The tool can miss details or hide unrelated numbers.
- Voice input uses your phone’s speech service, which may send audio off the device. Avoid speaking personal details.
- **Copy my loaded reports** includes your report numbers and text from the loaded feed. Other apps may read your clipboard.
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

Find the report by number in the selected view. Check the text and open any photo before choosing **Publish**. **Save details** updates the review without changing visibility. To keep a report private, choose a reason and tap **Keep hidden** or **Hide**. Use **Second reviews** to see requests from reporters. The public response field is visible to everyone after publication. Lock the panel when finished. It also locks after ten minutes of inactivity.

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

Open **Deployment checks** in the updated panel and review the [public launch requirements and product comparison](docs/COMMUNITY.md). Before accepting real reports, add individual moderator accounts with multi-factor authentication, record review decisions and arrange independent privacy and security reviews. Test on physical devices and slow connections. Publish clear policies for retention, corrections, takedowns and abuse reports.

</details>

### Private web form

The separate [Flask web form](docs/WEB_FORM.md) accepts text only. It uses its own database and offline review process. Approved reports appear as summaries on the website.

[API reference](docs/SERVER_SPEC.md) · [Android release guide](docs/CLOUD.md#notify-android-testers-of-an-update) · [MIT license](LICENSE)
