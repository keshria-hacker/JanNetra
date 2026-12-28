# Moderation and public launch requirements

**Decision for Android 0.7.0 and server 0.7.0 — test with fictional reports only.** The intended audience is the public. A public launch still requires the safeguards below. This assessment uses the project owner's audience choice, repository behavior and published product documentation. It does not include interviews or a field trial.

[Research and real-case pilot plan](REAL_CASES.md) · [AI lead exercises](AI_LEADS.md)

## Moderator walkthrough

[Install JanNetra Admin and see screenshots](ADMIN.md). Use the same desk in your browser or as a home-screen web app.

Use an authorized account on a trusted device. For a first exercise, choose the [local server](../START_HERE.md#run-the-community-server) and [fictional example](ANDROID.md#try-a-complete-report). Never forward a test report to a real authority.

1. Open `/admin` on the same server as the app. For local testing use [the local panel](http://127.0.0.1:8787/admin). For the shared test use [the Render panel](https://jannetra-test.onrender.com/admin). Only the operator should handle `ADMIN_KEY`. Find it in the local server environment file or the Render web service's **Environment** settings. Never use `JWT_SECRET` to sign in.
2. Select a row in **Needs review** or enter the report number without # and choose **Find** to search all views. Open the image and read the entire text. Look for names, small locations, faces, document numbers and indirect clues.
3. Check the audience first. For **Reviewers only**, use **Record outcome** and skip publication. For other reports, decide whether the original submission is safe to publish. The review desk publishes the full report and attached image. **Official response** appears publicly once published. Keep internal comments and personal details out of that field.
4. Under **Status and response**, **Save details** leaves visibility unchanged. **Publish** makes the submission public. **Hide** or **Keep hidden** requires a private reason on the test service. Choose the closest reason and confirm. If another reviewer changed the report, refresh and read it again.
5. Check **Second reviews** and **Flagged** separately. The counts can overlap. A second review should be independent whenever possible. **Keep hidden** or publication resolves the pending appeal. Under **Account actions**, a ban requires the report number and affects all reports by the author. Do not use it to dismiss a single disputed report.
6. Refresh the reporter’s **My reports** and check another test account's feed. Select **Lock panel** when finished. The panel also locks after ten minutes of inactivity or one minute in the background. Sessions expire after 30 minutes.

**Visibility and status are separate.** A report can be public while still marked **In review**. Changing the status to **Sent to authority** does not transmit anything. Confirmations and flags are reader signals, not independent verification. Keep allegations that might identify or endanger someone hidden. A correction or removal process must exist before accepting real reports.

## Geographic coverage

Area selection supports 249 countries and territories. The interface supports English and Hindi. Before accepting real reports in a region, establish local-language review and appeals, check publication and retention rules with qualified local advisers, and verify support contacts. Offer a safe way to request removal of information that could identify someone. A country appearing in the picker does not establish that these services exist there.

## Product comparison

| Reference | Documented workflow | JanNetra decision |
| --- | --- | --- |
| [FixMyStreet](https://github.com/mysociety/fixmystreet#readme) | Residents locate a problem, see existing reports and get updates. Location and type help route it to the authority. | Keep area and category search, duplicate suggestions and numbered updates. Avoid exact pins for sensitive allegations. A JanNetra submission does not file a government complaint. |
| [GlobaLeaks recipient guide](https://github.com/globaleaks/globaleaks-whistleblowing-software/blob/stable/documentation/user/recipient/index.rst) | Recipients filter reports by status and track activity, attachments and reminders. Some features depend on configuration. | Give moderators a separate second-review queue and count. Keep unresolved requests visible when saving details. Plan individual assignments and overdue reminders before scaling. |
| [SecureDrop](https://github.com/freedomofpress/securedrop#readme) | Newsrooms accept documents and communicate with anonymous sources. | Provide a narrow private response channel for review decisions. Avoid asking reporters to supply contact details. JanNetra uses ordinary HTTPS and server-linked accounts. Anyone requiring source protection should consider a specialist channel. |

## Acceptance criteria

| Person | Real-world need | Test and current scope |
| --- | --- | --- |
| Reporter | Understand who will see a submission | In an isolated production-mode test and on an authorized test service, submit a sample with a photo. A second account must see neither the report nor the image before publication. A moderator can see both. |
| Reporter | Understand a hidden decision | Choose a private reason in the panel. Refresh **You → My reports** on Android 0.7.0. Only the owner sees that reason in the app. Public reports exclude review metadata. |
| Reporter | Challenge a decision without sharing new information | Confirm **Request another review**. The app sends the report revision. The request stays private, appears once in the queue and survives a database restart. No email, identity document or extra narrative is needed. |
| Reviewer | Avoid accidental publication | Open **Second reviews**. Saving details leaves the request pending. A visibility decision ends it. The panel requires a reason to keep it hidden and a current revision. A stale edit must prompt a refresh. |
| Reader | Find related reports without unnecessary exposure | Search loaded pages by area, category, office or number. Verify private reports never appear in public results or counts. The mobile search terms stay local. |
| Operator | Distinguish availability from durability | Open **Status** or **Connected** in the header. Verify the storage types, test setting and update notice. Restore an isolated backup and open a sample photo. A health check alone cannot prove recovery. |

The Android history window covers the latest 50 submissions. An eligible hidden report gets one second-review request. Reviewers-only reports cannot be appealed into publication. Changing its visibility later does not reset this limit. The shared-key panel cannot guarantee a different reviewer. Moderators should check the dedicated queue because its ordering follows report IDs, not request age.

### Android 0.7.0 checks

- Try the journey in English and Hindi with TalkBack, a large system font, a small phone and a tablet. Check each step with the keyboard visible. Use Guide to find report history.
- Try continuing without a topic, time or enough text. Leave and resume a draft. Edit a reviewed draft and check that the privacy confirmation resets. Sending must stay unavailable if an attached photo fails to load.
- Test compact Feed, open a report and compare its status with the moderator panel. Verify that the number and current status match. Try a Hindi topic search and follow an Explore row into Feed.

### Area, currency and tracking checks

- Skip area selection on a fresh install. Check that Delhi is not selected automatically. Search for France by name and `FR`, tap **Include an amount** and enter `EUR 250` through the amount and currency fields, then switch areas. Confirm the previous amount cannot silently change currency.
- Publish the fictional example and compare the moderator amount with the public feed. Check that an older client omits the foreign amount. Try an unavailable catalog and confirm the original choices remain usable.
- Check that a numbered alert opens the correct report, read status survives restart and a withdrawn bookmark can be removed. Repeat with large text in English and Hindi.

## Public launch blockers

The following are proposed responsibilities. No team or response deadline has been confirmed.

| Owner | Evidence needed before real reports |
| --- | --- |
| Service operator | Set up persistent PostgreSQL and private photo storage. Require both at startup. Prove restoration after a restart and an isolated recovery drill. Set backup expiry, retention periods and deletion verification. Verify the hosting provider's billing limits. |
| Security lead | Replace shared moderator access with individual accounts, MFA, least privilege and revocation. Keep a restricted log of decisions without copies of evidence. Arrange an independent privacy and security review, including infrastructure logs. |
| Moderation lead | Publish evidence, verification and corrections standards. Establish an independent appeal reviewer and a staffed route for urgent removals and third-party complaints. Moderate comments or disable them before opening submissions. |
| Community lead | Field-test English and Hindi instructions with residents and accessibility users. Decide which cities, languages and agencies are supported. Explain emergency and official reporting alternatives. |
| Android maintainer | Secure a permanent release key and backup. Verify update continuity on physical phones, weak networks and process restarts. Publish a signed release only after approval. |
| Web maintainer | Review the separate Flask intake and its storage, disclosures and deletion process independently. It does not share Android accounts, appeals or moderation decisions. |

### What funding changes

[Funding and in-kind help](SUPPORT.md) could cover recurring service costs, independent assessments and staff time. Budget approval alone cannot establish safe publication. Before any real pilot, name the responsible people, publish the geographic scope and private contact channels, and record the results of the checks above.

## Pilot walkthrough

1. Back up test data first. Confirm which branch Render builds and which commit is active. Follow the [branch and deployment checks](CLOUD.md#match-the-server-to-the-app).
2. Upgrade the server and panel together. Startup checks the SQLite schema or applies pending PostgreSQL migrations. Version 0.7.0 adds the reviewers-only constraint and separate lead storage. Existing reports keep their prior publication rules. Check the restricted health panel. Older Android clients can continue reading history.
3. Install the matching Android build. Use two isolated accounts and invented details. Run the acceptance checks above. On an older server the app omits the second-review action.
4. Simulate a failed request, refresh and check that the same item appears once. Withdraw a sample report. Confirm the queue and public feed remove it and check photo cleanup.
5. Record results without real allegations, tokens or screenshots of personal data. If checks fail, pause intake and diagnose with the test copy. Avoid downgrading a live server with pending second reviews because the older queue cannot show them.
