# Public community reporting requirements

**Decision for 0.5.0 — test with fictional reports only.** The intended audience is the public. A public launch still requires the safeguards below. This assessment uses the project owner's audience choice, repository behavior and published product documentation. It does not include interviews or a field trial.

## Geographic coverage

Area selection supports 249 countries and territories. The interface supports English and Hindi. Before accepting real reports in a region, establish local-language review and appeals, check publication and retention rules with qualified local advisers, and verify support contacts. Offer a safe way to request removal of information that could identify someone. A country appearing in the picker does not establish that these services exist there.

## Product comparison

| Reference | Documented workflow | JanNetra decision |
| --- | --- | --- |
| [FixMyStreet](https://github.com/mysociety/fixmystreet#readme) | Residents locate a problem, see existing reports and get updates. Location and type help route it to the authority. | Keep city and category search, duplicate suggestions and numbered updates. Avoid exact pins for sensitive allegations. A JanNetra submission does not file a government complaint. |
| [GlobaLeaks recipient guide](https://github.com/globaleaks/globaleaks-whistleblowing-software/blob/stable/documentation/user/recipient/index.rst) | Recipients filter reports by status and track activity, attachments and reminders. Some features depend on configuration. | Give moderators a separate second-review queue and count. Keep unresolved requests visible when saving details. Plan individual assignments and overdue reminders before scaling. |
| [SecureDrop](https://github.com/freedomofpress/securedrop#readme) | Newsrooms accept documents and communicate with anonymous sources. | Provide a narrow private response channel for review decisions. Avoid asking reporters to supply contact details. JanNetra uses ordinary HTTPS and server-linked accounts. Anyone requiring source protection should consider a specialist channel. |

## Acceptance criteria

| Person | Real-world need | Test and current scope |
| --- | --- | --- |
| Reporter | Understand who will see a submission | In production and on the Render test service, submit a sample with a photo. A second account must see neither the report nor the image before publication. A moderator can see both. |
| Reporter | Understand a hidden decision | Choose a private reason in the panel. Refresh **You → My reports** in Android 0.4.3. Only the owner sees that reason in the app. Public reports exclude review metadata. |
| Reporter | Challenge a decision without sharing new information | Confirm **Request another review**. The app sends the report revision. The request stays private, appears once in the queue and survives a database restart. No email, identity document or extra narrative is needed. |
| Reviewer | Avoid accidental publication | Open **Second reviews**. Saving details leaves the request pending. A visibility decision ends it. The panel requires a reason to keep it hidden and a current revision. A stale edit must prompt a refresh. |
| Reader | Find related reports without unnecessary exposure | Search loaded pages by city, category, office or number. Verify private reports never appear in public results or counts. The mobile search terms stay local. |
| Operator | Distinguish availability from durability | Open **Deployment checks**. Verify the storage types, test setting and update notice. Restore an isolated backup and open a sample photo. A health check alone cannot prove recovery. |

The Android history window covers the latest 50 submissions. Each report gets one second-review request. Changing its visibility later does not reset this limit. The shared-key panel cannot guarantee a different reviewer. Moderators should check the dedicated queue because its ordering follows report IDs, not request age.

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

## Pilot walkthrough

1. Back up test data first. Confirm which branch Render builds and which commit is active. The Blueprint currently names `development`.
2. Upgrade the server and panel together. Startup adds review columns to SQLite or applies PostgreSQL migration 003. Check the restricted health panel. Older Android clients can continue reading history.
3. Install the matching Android build. Use two isolated accounts and invented details. Run the acceptance checks above. On an older server the app omits the second-review action.
4. Simulate a failed request, refresh and check that the same item appears once. Withdraw a sample report. Confirm the queue and public feed remove it and check photo cleanup.
5. Record results without real allegations, tokens or screenshots of personal data. If checks fail, pause intake and diagnose with the test copy. Avoid downgrading a live server with pending second reviews because the older queue cannot show them.
