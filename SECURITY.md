# Security and privacy during testing

JanNetra Android 0.7.0 and server 0.7.0 are under development. The public test service is unsuitable for real accusations, confidential documents or emergencies. There is no guaranteed response time or supported production release.

The [private review path](docs/REAL_CASES.md) limits publication through the application. It cannot stop a compromised operator or a reviewer copying information. The optional [AI inbox](docs/AI_LEADS.md) accepts untrusted text. Keep it disabled on shared demos. Never send private submissions to AI services.

## If you find a security issue

1. Stop once you observe the issue. Use a local test instance, accounts you control and invented data. Do not inspect another person's reports, test the shared host or download exposed material.
2. Look for **Report a vulnerability** in the [repository security tab](https://github.com/keshria-hacker/JanNetra/security). If available, use that private form. Describe the affected version, impact and smallest local example using fictional data.
3. If that option is absent, this project has no verified private reporting address listed here. If you are comfortable being publicly identified, you may [request a private contact](https://github.com/keshria-hacker/JanNetra/issues/new?title=Please%20provide%20a%20private%20security%20contact) without describing the issue. Otherwise wait for a verified private channel. Do not disclose details in a public issue or pull request.

Never include report text, photos, account tokens, admin keys, tracking codes, database copies or unredacted logs. GitHub issues are public. The security tab is for software problems. It is not a corruption reporting channel.

## If you accidentally shared sensitive data

- **Android** — If you still have access, find your own submission in **You → My reports** and use **Withdraw**. Keep the app installed until you have checked the result. A second review can lead to publication.
- **Web form** — Keep your tracking code private. It checks status only. Removal requires an authorized web operator. The Android moderator panel cannot remove web records.
- **Operators** — Limit further exposure, contain the incident and follow applicable notification obligations. If a key was disclosed, restrict access and replace it. Protect any data that must survive a restart before changing hosting settings. Do not copy reports into tickets.

Removal cannot recall copies already seen or saved. The project still needs a staffed confidential takedown route before launch.

## What the software protects

| Component | Current protection | Remaining exposure |
| --- | --- | --- |
| Android | No required name or phone, Keystore-backed token storage, manual masking and optional screenshot blocking | Device access, visible clues in text or photos, speech services and clipboard copies |
| Community server | Review before publication in the Render configuration, account checks and restricted hidden photos | Operators can read reports and link account activity. The test panel uses a shared key. |
| Web form | Encrypts submissions on the server before storage for offline review | The server receives the original text. A compromised server can capture it. |
| Network and updates | HTTPS for the cloud test build, package and signer checks for in-app updates | Hosting and download providers can see network metadata. Temporary build keys may differ. |

[Launch requirements](docs/COMMUNITY.md#public-launch-blockers) · [Server details](docs/SERVER_SPEC.md) · [Web form limits](docs/WEB_FORM.md#before-public-web-use)
