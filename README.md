# JanNetra

**Under development · Android test deployment on Render**

JanNetra is a community project for reporting corruption and following the outcome of a report. People can submit a description and an optional photo from Android. Moderators review submissions before they appear in the community feed.

> [!WARNING]
> **Use fictional reports and sample images only.** The free test server can lose accounts, reports and photos when it restarts or redeploys. JanNetra cannot guarantee anonymity. Do not use this deployment for real allegations or sensitive evidence.

[Check server health](https://jannetra-test.onrender.com/health) · [Moderator sign-in](https://jannetra-test.onrender.com/admin) · [Setup guide](START_HERE.md) · [API reference](docs/SERVER_SPEC.md)

## Try Android 0.4.0

The changes on `feature/durable-services` need a new APK. Private history, withdrawals, per-discussion names and the new moderation tools also need the matching server. The Render link above may still serve an earlier version.

- **Report** lets you draw black boxes on a local photo copy. Choose **Cover private details**, drag over anything identifying and tap **Apply to upload copy**. Check the full image and text in **Review before sending**. Contact warnings run on the phone and can miss details.
- **You → My reports** lists the last 50 submissions from this account, including private ones. Match the number to Alerts. **Withdraw** removes one report and its discussion. The server queues the attached photo for deletion. Copies others already saved can survive.
- **Explore** uses totals for the public register. A label indicates when the screen only has the reports loaded on this device. Choose the cities for **Following** under **You**.
- **You → App updates** checks [GitHub Releases](https://github.com/keshria-hacker/JanNetra/releases). Tap **Update** for a verified download and confirm in Android. Direct startup checks are optional. GitHub sees your IP address during checks and downloads. See [how to publish a compatible update](docs/CLOUD.md#notify-android-testers-of-an-update).

## Persistent storage and updates

The Android API supports PostgreSQL and private photo storage through Supabase. **Cloud storage needs configuration.** Secure any current SQLite data and uploads before changing Render settings or deploying. See the [migration and recovery guide](docs/CLOUD.md) for the one-time import, automatic schema upgrades, admin health indicators and optional Android release notices.

## What runs on Render?

The [Render Blueprint](render.yaml) deploys the Node.js API and moderation panel from the `server/` directory on the `development` branch. The Android app runs on your phone. The separate [private web form](#private-web-form) has its own database and deployment.

| Component | Where to find it | Purpose |
| --- | --- | --- |
| Android app | [Kotlin and Jetpack Compose](android/) | Submit reports, browse the feed and check Alerts |
| Community API | `https://jannetra-test.onrender.com` | Connect the app to the shared test server |
| Health check | [Open /health](https://jannetra-test.onrender.com/health) | Check that the API responds and can read its database |
| Moderation panel | [Open /admin](https://jannetra-test.onrender.com/admin) | Review, publish or hide community reports |
| Private web form | [Flask application](app.py) | Encrypt submissions before storage and publish separate summaries |

The API address has no homepage. **Use the health check** to test connectivity. A healthy test deployment returns `{"ok":true,"service":"jannetra-test"}`.

## Try the Android app

1. Install the cloud test APK built from the branch you want to test. If you already have the emulator version, look for the **Test server** warning in the cloud app. Both versions can be installed together.
2. Open JanNetra on Wi-Fi or mobile data. The [default server address](android/gradle.properties) is built into the APK. No QR code, shared Wi-Fi or running computer is required.
3. Submit a fictional report. It stays out of the feed while awaiting review. Check **Alerts** for updates.
4. An authorized moderator can open the [review queue](https://jannetra-test.onrender.com/admin), inspect the text and photo, and select **Publish**. Saving a status alone leaves a private report hidden.
5. Refresh the feed to see the published report. Publication makes the full description and attached photo public.

### If the app shows “No connection”

- Open [the health check](https://jannetra-test.onrender.com/health) on the same phone. The free service may need a minute to wake up. Once it responds, return to JanNetra and tap **Try again**.
- If the check succeeds but the app still fails, confirm you installed the cloud test build. Older builds may point to the Android emulator at `10.0.2.2`.
- If the check keeps failing, the project owner should check the service status, deploy logs and usage limits in the [Render dashboard](https://dashboard.render.com/).

## Build and run locally

| Goal | Instructions |
| --- | --- |
| Build the APK for the current Render service | With JDK 17 or 21 and Android SDK 36, open `android/` and run `gradlew.bat :app:assembleDebug` on Windows or `bash gradlew :app:assembleDebug` on Linux or macOS. |
| Test a different Render deployment | Run [Build-Cloud-Test.bat](Build-Cloud-Test.bat) on Windows and enter the service’s public HTTPS URL. |
| Run the community API on Windows | Double-click [Start-JanNetra.bat](Start-JanNetra.bat). It starts a separate local server on port 8787. |
| Connect an emulator to that local server | From `android/`, run `bash gradlew assembleDebug -PapiBaseUrl=http://10.0.2.2:8787/`. |
| Run the app with built-in sample data | From `android/`, run `bash gradlew assembleDebug -PapiBaseUrl=`. |
| Run the community API tests | With Node.js 24 installed, run `npm ci` and then `npm test` in `server/`. |

The standard Gradle build writes `android/app/build/outputs/apk/debug/app-debug.apk`. For setup on a physical phone or a new Render service, see [START_HERE.md](START_HERE.md).

## Privacy and moderation

Android accounts use pseudonyms. The app selects a fresh alias for each report by default and leaves comments off. The moderation queue omits stable account IDs and aliases, but database operators can still link activity. Details in text or photos may identify people even after photo metadata is removed.

The Render test panel uses a shared `ADMIN_KEY`. Authorized maintainers can find it in the service’s **Environment** settings. Keep it and `JWT_SECRET` out of the APK, Git history, screenshots and support requests. Use the report number within the selected view to find a submission. Inspect any evidence photo before publishing. The panel locks after ten minutes of inactivity.

### Before a public launch

- Verify the configured database and photo bucket survive a redeploy, then test backup restoration.
- Restrict moderator access, add individual sign-ins with multi-factor authentication and record moderation decisions.
- Test on physical devices and slow networks, and arrange independent security and privacy reviews.
- Define retention periods, corrections, takedown procedures and a contact for reporting abuse.

## Private web form

The separate Flask site accepts text only. Its server receives the original text and encrypts it before storage using PyNaCl. A reviewer decrypts submissions offline and writes a separate public summary. Android moderators cannot review these submissions through the Render panel.

<details>
<summary>Set up Flask, review reports offline and prepare for deployment</summary>

### Local web development

Use Python 3.12 on Linux with SQLite 3.35+. Run from the checkout. For synthetic data only, initialize a fresh development instance once.

```sh
python -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
python -m pytest -q
python -m flask init "$(python -m flask keygen instance-dev.key)"
python -m gunicorn --bind 127.0.0.1:8000 app:app
```

On subsequent starts activate the environment and run only Gunicorn. Browse locally on port 8000. Never reuse the development key or database for real reports. If a local key is missing, use a new JAN_DATA directory and new key filename for a fresh development instance. Existing ciphertext requires the original key.

### Offline review and publication

Generate a production key **on a separate trusted review machine** with the same software installed. Run `python -m flask keygen /secure/reviewer.key`. Securely back up that private file. Transfer only the printed public hex to the server. Set JAN_DATA to a new, persistent directory owned by the dedicated service account with permissions 0700. Run `python -m flask init PUBLIC_HEX` as that account. Confirm the key fingerprint or full public hex over a trusted channel.

1. Make a consistent SQLite backup of reports.db using the SQLite backup API. Transfer it securely to an isolated reviewer directory. On that machine run `JAN_DATA=/secure/snapshot python -m flask review /secure/reviewer.key`. Output contains private data in JSON arrays of category, area and narrative. Keep it out of logs, shared terminals and clipboard services. Treat the text as untrusted.
2. Independently verify facts. Check for indirect identifiers and obtain editorial and legal review. On the server with the same JAN_DATA as the service, run `python -m flask publish NUMBER --topic Other`. Choose the appropriate category from --help. Enter only the cleared title and summary at the prompts. Publication clears the encrypted original from the active record.
3. To reject a submission or withdraw a publication use `python -m flask remove NUMBER`. Tracking then shows no match. Dispose of snapshots according to your retention policy. Deletion does not revoke copies or clear old backups.

### Before public web use

This is an unaudited implementation. It cannot guarantee anonymity. A compromised server can capture submissions before encryption, change the public key or modify published content. Sealed boxes protect stored text against database disclosure when the private key stays separate. They do not authenticate reporters. Record order, ciphertext length and publication metadata remain observable. Network operators may see IP addresses. Tracking codes are random 128-bit bearer secrets stored as SHA-256 hashes.

- Set JAN_ORIGIN to the exact HTTPS origin without a path, e.g. https://reports.example.org. Bind Gunicorn only to 127.0.0.1:8000 on a dedicated trusted host. Use a single local TLS reverse proxy. Reject other hosts, redirect HTTP before serving content, overwrite Host with the canonical host, X-Forwarded-Proto with https and X-Real-IP with the actual client IP. Strip other incoming forwarding headers. Never expose Gunicorn directly. Verify TLS, origin checks and all forms through the real proxy.
- Disable access logs, request body logging, caching, analytics and error capture of personal data across the stack. Limit body size to 32 KiB and configure timeouts and abuse controls at the proxy. The application limits submissions to five and lookups to thirty per address per 15-minute window. Shared networks can reach these limits together. Address digests expire at window end and are purged on the next accepted-origin form request.
- Restrict shell and database access, require MFA for operators, encrypt disks and backups, test restoration, monitor disk usage, patch dependencies and arrange independent security review. SQLite targets a single host with modest traffic.
- Establish reviewer staffing, retention deadlines, corrections and takedown contacts, legal compliance, incident response and a privacy notice reflecting actual infrastructure before soliciting real reports. There is no automated retention or verification service.

</details>
