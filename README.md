<p align="center">
  <img src="docs/banner.svg" width="100%" alt="जननेत्र: भ्रष्टाचार के ख़िलाफ़ आवाज़ उठाएँ। नाम, ईमेल या फ़ोन नंबर की ज़रूरत नहीं है।">
</p>

# JanNetra

JanNetra is an independent, open-source Android app for reporting suspected corruption. You can send a report and track its review without giving your name, phone number or email.

> [!WARNING]
> **Under development · Test with fictional reports and sample photos only.**
> The test server can lose data. Operators can read submissions. **Allow publication** permits sharing the full report and photo. Choose **Reviewers only** to block publication in the app. JanNetra cannot guarantee anonymity.

**We need funding to run a reliable public service.** The free Render server is for testing. A public launch needs dependable hosting, private storage, backups, security reviews and trained moderators. [How to support JanNetra](docs/SUPPORT.md).

[![Download Android test APK](docs/download-android.svg)](https://github.com/keshria-hacker/JanNetra/actions/runs/52230589096/artifacts/18022744341)

**Android 8.0+** · Test build 0.7.0 · 14.4 MB APK · GitHub sign-in required

[Try a sample report](docs/ANDROID.md#try-a-complete-report) · [Privacy](#who-can-see-a-report) · [Setup](START_HERE.md) · [What changed](CHANGELOG.md)

## What JanNetra does

Imagine a fictional office asks for a fee without a receipt. You can describe the request, leave out the location and submit it for review. Choose **Reviewers only** to keep the report out of the feed. If you allow publication and a moderator publishes the report, others can find it in the community feed. If the moderator keeps it hidden, you can check the reason and ask for a second review when eligible.

JanNetra operates independently of government agencies. Submitting a report does not file an official complaint, start an investigation or contact emergency services. Publication and community confirmations do not prove an allegation. In immediate danger, contact local emergency services when safe.

## Install on your phone

1. Sign in to GitHub in your browser and tap [Download Android test APK](https://github.com/keshria-hacker/JanNetra/actions/runs/52230589096/artifacts/18022744341). The APK downloads directly.
2. Open `JanNetra-Android-Test.apk` in **Downloads** and tap **Install**. If Android asks, allow installs from that browser or file manager. You can switch the permission off afterward.
3. Open **JanNetra** and tap **Start**. You can choose an area and change your public name later. Open **Guide** at the top of the screen whenever you need help.

GitHub sign-in is only for the download. This APK is configured to connect to the Render test server over Wi-Fi or mobile data. No QR code or computer is needed.

**Is private reporting available?** Android 0.7.0 needs the matching server for **Reviewers only**. The Render test server may still be running an older version. If the option is unavailable, stop and try later. **Allow publication** can make the full text and photo public.

**Already installed?** Keep your existing app if Android reports a signing conflict. Uninstalling or clearing storage can permanently remove access to your account.

<details>
<summary>Verify the download or find a newer build</summary>

This is a debug-signed test APK. Its [GitHub build](https://github.com/keshria-hacker/JanNetra/actions/runs/52230589096) recorded this SHA-256 checksum for the file linked above.

```text
d72b080c4413227f6fdc89e1261be4f9a1f19a00b7e09c09c34f3adc5d77ba2e
```

GitHub schedules this test download to expire on March 28, 2027. If the link stops working, open [builds from main](https://github.com/keshria-hacker/JanNetra/actions/workflows/build.yml?query=branch%3Amain), select a successful build and tap **JanNetra-Android-Test.apk** under **Artifacts**. Each build has its own checksum and may use a different signing key.

</details>

## Try a fictional report

<p>
  <img src="docs/preview/welcome.png" width="30%" alt="Welcome and privacy limits in English">
  <img src="docs/preview/report.png" width="30%" alt="Step 1 asks for a topic, time and description">
  <img src="docs/preview/welcome-hi.png" width="30%" alt="Hindi welcome screen in dark mode">
</p>

*Android 0.6.0 previews from a simulated device. The app follows your phone’s language and supports English and Hindi.*

1. Tap **New report** on Feed. Choose a topic and time, then describe [this fictional example](docs/ANDROID.md#try-a-complete-report).
2. Tap **Continue to details**. Choose **No specific area** and skip the other optional fields.
3. Tap **Review before sending**. Choose **Reviewers only** for a private test or **Allow publication** for a public test. Check the text and photo, confirm the privacy check and tap **Send report** once.

Open **My reports** on Feed to see the decision. If the connection drops, check your history before trying again.

| If you see | What it means |
| --- | --- |
| **Reviewers only** | Reviewers can record an outcome. The app cannot publish the story or photo. |
| **Pending** | The submission is waiting for review. No response time is guaranteed. |
| **Public** | Other users can read it. Anyone with a public photo link can see the image. |
| **Hidden** | Check the reason in **My reports**. For eligible decisions, you can request a second review once. |

You can withdraw your report. Withdrawal removes it from the service and queues the photo for deletion. Copies others saved can remain.

## What you can test in 0.7.0

- Choose an area or leave it out. The app requests no GPS access. With the matching server, search 249 countries and territories and choose from 162 currency codes.
- **Prepare a photo** by covering identifying details on the upload copy. Check it yourself before sending.
- **Follow a report** through numbered alerts, saved items and review history. Return to a draft while the app is still running.
- **Explore** report counts by area, topic or office. Tap a row to filter Feed. Try **Compact view** to browse without loading photo previews.
- Open **You → Display and privacy** to change the theme, enlarge text or hide the app when you switch away.

[Android walkthrough and troubleshooting](docs/ANDROID.md) · [What still needs testing](docs/COMMUNITY.md#acceptance-criteria)

## Who can see a report?

| Stage | Who has access |
| --- | --- |
| Before sending | The draft stays in app memory. Voice input may send audio to the phone’s speech provider. |
| Waiting for review | The configured test service receives your text and any uploaded photo. Operators and authorized reviewers can access them. |
| After publication | Readers can see the report, public alias, photo and any public replies. Details in the story or image may identify someone. |

The Android app suggests a new public name for each report and starts with comments off. The server can still link activity to an account. Hosting providers may see IP addresses. A new alias cannot hide a distinctive event, a face or a document number. **Keep real allegations, identifying details and original evidence out of this test.**

The [separate web form](docs/WEB_FORM.md) uses its own database and private tracking codes. It accepts text only and publishes reviewed summaries. Android reports do not appear in its register.

## Connection and updates

**No connection?** Open **You → Connection and updates → Server connection** and check for `jannetra-test.onrender.com`. The free service may need time to wake up. Tap **Try again**. The [health check](https://jannetra-test.onrender.com/health) indicates availability. The [area list](https://jannetra-test.onrender.com/v1/places) checks for the newer reporting options.

**Only seeing the original cities?** Android and the server are updated separately. The app keeps its original choices when it cannot load the full list. The version on GitHub may be newer than the live server.

**How will I get updates?** This download is a temporary GitHub Actions build. **You → Connection and updates → App updates → Check GitHub for updates** looks for compatible [GitHub Releases](https://github.com/keshria-hacker/JanNetra/releases). It will not offer every test build. Android asks you to confirm installation.

## Can AI agents help?

An agent can flag a discrepancy in a public document for an independent human check. For example, a fictional budget might list twelve benches in one table and ten in another. The agent must include a source, where to look and what might explain the difference.

The [AI inbox](docs/AI_LEADS.md) is private and switched off by default. It has no publish button. Try the [fictional example](server/examples/fictional-lead.json) locally. Never give an agent access to private case files or the admin key.

## Help JanNetra reach public testing

We welcome help with hosting credits, accessibility testing, translation, moderation planning and independent security review. Funding alone will not open the service to real reports. We also need tested recovery, safer moderator access and clear ways to request corrections or removal.

- [What we learned from other reporting projects and what a real pilot needs](docs/REAL_CASES.md)
- [Funding needs and ways to help](docs/SUPPORT.md)
- [Report a bug or contribute](CONTRIBUTING.md)
- [What to do about a security concern](SECURITY.md)

## JanNetra Admin

Authorized moderators can [install the review desk on a phone or computer](docs/ADMIN.md) once the updated server is deployed. The desk opens separately from the public app and needs a connection. Use a trusted device and fictional reports only.

## Project guides

| I want to… | Start here |
| --- | --- |
| Install, report or troubleshoot | [Android guide](docs/ANDROID.md) |
| Run a local test or build an APK | [Setup for Windows, macOS and Linux](START_HERE.md) |
| Review a sample report or plan a pilot | [Moderation and launch requirements](docs/COMMUNITY.md) |
| Understand accounts, API routes and data | [Server reference](docs/SERVER_SPEC.md) |
| Configure Render, backups or Android releases | [Cloud operations](docs/CLOUD.md) |
| Run the independent text-only website | [Web form guide](docs/WEB_FORM.md) |
| Find a development task | [Contributor task briefs](docs/PROMPTS.md) |

[Changelog](CHANGELOG.md) · [MIT license](LICENSE)
