# Changelog

These entries describe changes in the source. A version listed here may not be deployed or available as a signed GitHub Release. [Test installation](README.md#install-on-your-phone) · [Server checks](docs/CLOUD.md#match-the-server-to-the-app)

## 0.7.0 · Android and community server test build

Android version code 10. Use fictional material only. [Pilot readiness and research](docs/REAL_CASES.md)

- Choose **Reviewers only** or **Allow publication** in English or Hindi. Private reports stay off the public feed, including their photos. Record outcomes in the review desk and track them in **My reports**.
- Added a disabled-by-default [AI inbox](docs/AI_LEADS.md) with per-source access, review stages, private outcomes and 30-day expiry. The example client validates locally unless explicitly told to send.
- Upgrade the backend and admin desk together. Database changes preserve existing report behavior. Older clients submit publication-eligible reports. A new Android client never redirects a private report to the older endpoint.

## 0.6.0 · Android test build

Android version code 9. Works with server 0.5.0. No server, permission or database changes.

- Start without choosing an area. Find a guide, an example and shortcuts to new and existing reports.
- Choose a topic and time, add optional details, then check visibility, the photo and privacy settings. Return to earlier steps without losing a draft while the app remains open.
- Browse a compact feed, search with localized area and topic names, compare counts by group and see a report’s current status.
- Use a navigation rail on wider screens, larger labels, light and dark themes and grouped settings in English and Hindi.
- Fixed a startup crash when the sample feed finished loading immediately.

## Documentation updates after 0.5.0

- Added a fictional reporting exercise, moderator walkthrough, privacy limits and public launch requirements.
- Explained the need for [funding and practical support](docs/SUPPORT.md), how to contribute and how to request a private security contact.
- Updated the README download to the 0.5.0 main build and separated test artifacts, deployments and signed updates. No app or server code changed.

## 0.5.0 · Android and server test build

Android version code 8. Use the matching server for the new reporting options.

- Choose from 249 countries and territories or omit the area. Search by local name, English name or country code. Skipping setup no longer selects Delhi. Existing saved areas stay unchanged.
- Check the currency when reporting an amount. The server supports 162 currency codes. Older clients omit amounts they cannot label correctly.
- Added procurement, public works, courts, elections and licensing. Reports can also cover older incidents and uncertain dates.
- India-specific guidance depends on the selected area. The app does not request GPS permission.
- Deploy the server update to enable the new choices. Existing reports require no schema change.

## 0.4.4 · Android test build

- Alerts now show timestamps when available, an unread count and related updates by report number. Opening a numbered alert marks it read. Read markers are local fingerprints, capped to the loaded inbox when updated. The first upgrade starts with an unread inbox.
- Saved report numbers remain available even after refreshing the feed. Older reports can be fetched individually, and unavailable bookmarks can be removed. Typing a search does not trigger a server lookup.
- Continue an in-memory draft from Feed. Sending or discarding clears its category, location and timing for the next report.
- Review the full photo preview and confirm the privacy check before sending. Voice input prompts before opening the device speech service.
- Existing server APIs are sufficient for these changes. Second reviews still require server 0.4.3 or later.

## 0.4.3 · Community review test

- Reports submitted in production start private even when the development override is set. Existing reports keep their visibility.
- Android shows the moderator’s private reason and offers one second review for a hidden decision on a compatible server. A request never publishes the report.
- The moderator panel adds a second-review queue, reason selection and deployment checks. Production and Render test decisions require the latest report revision.
- SQLite and PostgreSQL preserve review metadata through schema upgrades and snapshot import. See the [launch requirements](docs/COMMUNITY.md) for remaining blockers.

## 0.4.2 · Android test build

- Tap a numbered alert or the confirmation after sending a report to check its status. Search the latest 50 submissions by number, category or city in **You → My reports**. Filter by pending, public or hidden.
- Search the loaded feed with an exact number like `#42`, or combine words across the city, category, office and description. Filter by status, saved reports and photos. Tap a city, category or office in Explore to start a search.
- Load older results explicitly while filtering. If the connection drops, retry the same page without losing previous matches.
- Mask detected contact details in the description, office or comments before sending. Undo is available until you edit or leave the field’s screen. Review the remaining text and photos for identifying details.
- Copying your loaded reports requires confirmation and excludes the account alias. The report text itself can still identify you.
- Add missing Hindi labels and check translations and PostgreSQL recovery in GitHub Actions.

## 0.4.1 · Android test build

- Open **You → Server connection** to see the server name, the last time both the feed and alerts loaded, and a button to check again. The free Render service may need a minute to start.
- A failed refresh keeps the last results visible. Feed and alert errors appear separately. Reading an alias or saving a report no longer clears the connection warning.
- The app shows a report number when the server accepts a submission. Use **My reports** to track it. If a response is lost, check your history before editing the draft. Retrying an unchanged draft in the same app session reuses its request ID and any confirmed photo upload.
- If the server rejects a session, JanNetra pauses. **Try again** retries the existing account. **Start a new account** requires confirmation and discards local access, saved items and the current draft. It leaves reports on the server.
- The app keeps the prepared photo path and photo fingerprint out of Android’s saved screen state.

## 0.4.0 · Android and server

- Added report history, individual withdrawals, photo masking, a review screen and verified GitHub updates.
- Added moderator queue counts and report lookup. New comments use a separate reader name in each discussion.
- Added optional PostgreSQL and private photo storage. See the [cloud setup and recovery guide](docs/CLOUD.md) before changing an existing deployment.

## 0.3.0 · Defect fixes

### Reliability and access

- Fixed an Android issue that could close a report immediately after opening it.
- Applied server rate limits and fixed Windows startup with `npm start`.
- Fixed an Android crash during failed sign-in or when the server address was incorrect.
- Stopped automatic replacement of banned accounts and prevented newly created accounts from immediately hiding reports through flags.
- Updated the server authentication dependency to `@fastify/jwt` 10.

### Privacy and data
- "Delete my reports" now deletes the photos too. Taken-down photos and comments are no longer served.
- "Delete account" no longer wipes the phone when the server did not confirm the delete.
- A dropped connection during token refresh no longer loses the account.
- Sent photos are removed from the phone's cache.
- Production refuses weak secrets.

### Everyday use
- Switching tabs or using Hide keeps what you typed and where you scrolled.
- Your own report no longer offers "I saw this too".
- Comments no longer disappear after a refresh.
- "Hide when I leave" no longer triggers for the photo picker, voice input or rotation.
- A saved draft can no longer be replaced by an empty one.
- Status bar icons stay readable when the app theme differs from the phone.
- Fixed wrong labels ("Got it" on filters, "Sending" while preparing a photo).
- Removed two alert switches that did nothing, and the text that promised alerts before push exists.
- Feed pages can no longer skip reports.

### Added
- Moderation web page at /admin.
- Gradle wrapper and a GitHub Actions workflow that builds the APK.
- Caddy, systemd and backup files.
- START_HERE.md.
