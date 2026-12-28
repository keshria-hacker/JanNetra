# JanNetra Admin

The review desk is a separate web app for authorized moderators of Android reports. It runs on the same server as the Android app. It has its own icon and sign-in. The public APK needs no admin permissions or credentials.

> **Under development. Use fictional reports and sample photos only.** The service still relies on one shared admin key. Someone with the key can see unpublished material and make decisions. Keep it private. The separate [web form](WEB_FORM.md) has its own review process.

<p>
  <img src="admin/mobile-login.png" alt="Sign-in and Install app button" width="30%">
  <img src="admin/mobile.png" alt="Phone queue with three fictional reports" width="30%">
  <img src="admin/night.png" alt="Fictional report in dark mode with separate review and account controls" width="30%">
</p>

## Install on a trusted device

1. First confirm the operator has deployed the new panel. Open the [Render test desk](https://jannetra-test.onrender.com/admin) in a regular browser tab. Verify the exact hostname and HTTPS before entering a key. If you see the old panel, check the deployed server revision. No change to the Android APK is needed.
2. **Before signing in**, tap **Install app**. If the browser shows instructions, use the steps below. Only add the app to a device you control and protect with a screen lock.
3. Open **JanNetra Admin** from the home screen. Sign in with the admin key for that exact server. On Render, the operator can find `ADMIN_KEY` under the web service’s **Environment** settings. Never enter `JWT_SECRET`, put the admin key into a link, or send it in a message.
4. Use **Lock panel** when finished. Close the browser tab too if you signed in there separately.

| Device | How to add the app |
| --- | --- |
| Android with Chrome | Open the ⋮ menu, then **Add to home screen → Install**. |
| iPhone or iPad with Safari | Tap **Share → Add to Home Screen**. Enable **Open as Web App** when offered. |
| Desktop with Chrome or Edge | Use the install icon in the address bar or the browser menu. |

Some browsers offer only a shortcut or bookmark. The same features work in a regular tab. The desk needs a connection for loading reports and making decisions. It has no offline report library or background submission queue. Reload to pick up a new deployment.

For local development, [start the test server](../START_HERE.md#run-the-community-server) and open [the desk on that computer](http://127.0.0.1:8787/admin). On a phone, localhost points to the phone itself. Never enter an admin key on a plain HTTP network address. Keep private deployment restrictions in place.

## Private review in 0.7.0

**View → Reviewers only** shows reports whose authors withheld permission to publish. Select a report and use **Record outcome**. Choose **Reviewed privately** or a specific reason. Only the author and review team see this decision. The server rejects publication, public status changes and official responses for these reports. They stay separate from hidden reports eligible for a second review. Never copy private material into another report.

**AI leads** opens a separate private inbox. Intake is disabled unless an operator configures approved sources. Open a new lead, select **Start checking**, then change the stage to **Checking** to finish. Check the original independently. Close unsafe leads with **Unsafe** to remove the submitted content. [Verification and retention guide](AI_LEADS.md#human-verification-and-retention)

## Review one report

**Find it.** Choose **Needs review**, **Second reviews**, **Flagged** or **Published**. Counts overlap. Use **View** for private and hidden reports or all reports. To look up an exact report across all views, enter its number without the # and choose **Find**. **Refresh** reloads the current view. **Load older reports** fetches up to 25 more.

**Read it.** Select a row. On a phone, **Back to queue** returns to the list. Check names, precise locations, documents and anything else that could identify someone. If there is a photo, open it and check the entire image before considering publication. If you cannot check it, keep the report private.

**Choose an action.**

| Action | Effect |
| --- | --- |
| **Status and response → Save details** | Updates the status and official response without changing visibility. On published reports anyone can read the response. A status change does not contact an authority. |
| **Publish** or **Keep public** | Shows the full report and any attached photo and response. Check the preview and confirm the privacy check. |
| **Hide** or **Keep hidden** | Requires a reason visible to the author and moderators. Choose a reason and confirm. |
| **Account actions → Ban author** | Blocks the author and hides all their reports. Enter the report number to confirm. The desk cannot reverse this action. |

Publication and hiding also save the displayed status and response, clear flags and complete any pending second review. A second review should be independent. See the [moderation guide](COMMUNITY.md#moderator-walkthrough) for the full walkthrough.

[See the desktop layout](admin/desktop.png)

## If something goes wrong

- **Another moderator changed the report.** Refresh and read the latest version before deciding. A stale decision or ban is rejected.
- **Connection dropped during a save.** The server may have received it. Reconnect and look up the number before repeating an action. No decision is automatically retried.
- **Server appears unavailable.** Tap **Status** on mobile or **Connected / Check server** on desktop to inspect database and photo storage checks. These checks cannot verify a backup restore.
- **You switched apps.** When the browser reports that the page is hidden, a privacy cover appears. Tap **Return to desk** to resume within a minute. The cover is not a screenshot blocker. Anyone with an unlocked device could dismiss it.
- **You were signed out.** The desk locks after 10 minutes without activity or a minute in the background. Server sessions end after 30 minutes or on restart. Unsaved changes are lost. Signing back in and checking the queue is safer than trying to recreate a decision from memory.
- **The key may have leaked.** Contact the operator privately, rotate the key and restart every server instance to clear active sessions. Protect temporary test data before restarting. Follow the [security guidance](../SECURITY.md).

## Operator checklist

Use HTTPS and restrict moderator access. The [sample Caddy configuration](../server/deploy/Caddyfile) deliberately blocks the public admin path. Use an approved private route. Individual accounts, MFA, access revocation and a private audit process remain [public launch requirements](COMMUNITY.md#public-launch-blockers).

The browser exchanges the key for a session token kept in memory. A manual lock requests revocation. Network failure or closing the browser can delay revocation until expiry. The server keeps session digests in one process, so a restart signs everyone out and a load-balanced deployment would need shared session management. See [API details](SERVER_SPEC.md#api-routes).

For a browser smoke test, run `npm ci` and `npm test` in `server/`. With Python Playwright and Chromium installed, run `python check-admin.py` there. It starts a temporary loopback server and uses fictional data. Physical phone testing, including app switching, home-screen installation, and screen readers, is still required.
