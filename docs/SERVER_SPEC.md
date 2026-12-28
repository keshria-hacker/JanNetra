# JanNetra community API 0.7.0

[Local setup](../START_HERE.md#run-the-community-server) · [Cloud operations](CLOUD.md) · [Moderator walkthrough](COMMUNITY.md#moderator-walkthrough) · [Server source](../server/server.js)

## How the pieces fit

The Android client sends reports to a Node.js Fastify service. The same process serves the moderation page, accepts review decisions and exposes published reports to other accounts. The [Flask web form](WEB_FORM.md) is a separate application.

| Component | Local default | Hosted option |
| --- | --- | --- |
| Community records | SQLite with WAL | PostgreSQL in the private `jannetra` schema |
| JPEG uploads | Files in `uploads/` | Private Supabase Storage bucket |
| Report review | [Browser or installed web app](ADMIN.md) at `/admin` | Same panel with restricted operator access required before public launch |
| Alerts | Stored per account | Same API. No background push service is configured. |

The free Render Blueprint still defaults to instance-local files. Review [storage and recovery](CLOUD.md#persistent-storage) before any redeploy. For API tests, run `npm ci` and `npm test` in [server/](../server/).

## Configuration

Use [the environment template](../server/.env.example) for local development. The [Windows launcher](../Start-JanNetra.bat) handles first-run secrets. On a host, use private environment settings.

| Setting | Meaning | Default |
|---|---|---|
| PORT, HOST | Where it listens. Use HOST=127.0.0.1 behind Caddy | 8787, 127.0.0.1 |
| JWT_SECRET, ADMIN_KEY | Long random strings. Weak values are refused when NODE_ENV=production | none |
| REVIEW_FIRST | Hold new reports for explicit publication. Setting 0 enables immediate publication only outside production and Render test mode. Existing reports are unchanged. | 1 |
| TRUST_PROXY | Set 1 only behind a trusted loopback proxy that rewrites client headers | 0 |
| SIGNUPS_PER_HOUR | New accounts per IP. Mobile networks share IPs, so do not set it too low | 30 |
| REPORTS_PER_HOUR | Reports per account | 10 |
| FLAG_THRESHOLD, FLAG_MIN_AGE_HOURS | Flags needed to hide a report, and how old an account must be for its flag to count | 5, 24 |
| DB_FILE, UPLOAD_DIR | Where data is kept | ./jannetra.db, ./uploads |
| NODE_ENV, RENDER_TEST | Production requires distinct secrets of at least 24 characters without placeholder prefixes. Production or Render test mode enforces review. Render test mode trusts one proxy hop. | Local template uses development, test mode off |
| REQUIRE_CLOUD | Fail startup if database or hosted storage settings are missing | Off |
| AGENT_SOURCES | Optional agent names, key digests and exact source hosts. See [private AI intake](AI_LEADS.md). | Intake disabled |
| APK_VERSION_CODE, APK_RELEASE_TAG | Set together only for a published, signed update. See [release instructions](CLOUD.md#notify-android-testers-of-an-update). | No announcement |

## Identity and privacy

- First connection uses `POST /v1/auth/anonymous`. The server makes a random UUID and a random name. No personal name, phone number or email is required.
- Access token lasts 15 minutes. Refresh token rotates on every use and only its hash is stored. The token just used stays valid until the new one is used, so a dropped connection does not lose the account.
- Android refreshes an expired access token and retries the original request once after successful renewal. If the refresh endpoint returns 401, the app pauses and offers a retry with the saved credentials. Starting over requires confirmation and retires the old client. It does not delete the old account on the server.
- A banned account gets 403. Access errors, rate limits and temporary outages do not trigger replacement accounts.
- "New name" changes the name on future posts. Android requests a new public alias by default for each report. Author replies use the report alias. New replies by other readers use a separate random name in each discussion. Earlier comments can still show an account alias. Public report and comment timestamps are rounded down to the UTC day. The database still links activity.
- Deleting an account removes its database records and queues photo deletion. Prior downloads and backups can survive.
- Fastify request logging is off. Health transitions and operational warnings can still appear. Disable access logging in the proxy and review provider-level logs.
- The app re-encodes photos, which removes EXIF (GPS, phone model). The server accepts JPEG up to 5 MiB and 16 megapixels, then normalizes and re-encodes it. The evidence hash describes the served bytes. Visual details can identify people. Unattached uploads expire after a day, with cleanup in batches every 15 minutes.

Android encrypts account tokens using Keystore-backed storage and keeps new drafts in memory. Losing the installation can mean losing the account. Network providers may observe IP addresses. Operators can read submissions and link activity to accounts. See the [privacy limits](../SECURITY.md#what-the-software-protects).

## API routes

Use HTTPS outside local debug testing. Send JSON unless the route accepts a multipart upload. The image route returns JPEG, the event stream uses server-sent events and successful deletions may return no body.

- **Public** — `/health`, `/v1/places`, `/v1/release`, the two authentication routes, the admin page and its static assets. The refresh request requires its own secret. A visible report's JPEG can be fetched without a token.
- **Community account** — Send `Authorization: Bearer <accessToken>` for the remaining `/v1/` routes. Public feed visibility means any community account can retrieve the item.
- **Moderation** — The desk exchanges `x-admin-key` for an in-memory `x-admin-session` token. Data routes and hidden evidence accept either credential unless otherwise stated. Sessions last at most 30 minutes, cannot renew and are invalidated on process restart. The server keeps at most 128 active session digests in memory and evicts the oldest when full. Never include credentials in URLs.

| Method and path | What it does |
|---|---|
| POST /v1/auth/anonymous | Create account. Returns userId, alias, accessToken, refreshToken |
| POST /v1/auth/refresh {refreshToken} | Returns a new pair. The presented refresh token remains valid until replaced on a later refresh. |
| GET /v1/me | alias, report count, confirmed count, trusted |
| POST /v1/me/alias | New random name |
| GET /v1/places | Public catalog of regions, currencies, categories and whenOptions. Use the exact wire values even when labels are translated. |
| GET /v1/me/reports | Latest 50 submissions for this account. Includes id, city, category, status, hidden, reviewed, revision, reason and appeal. Appeal values are 0 (unused), 1 (pending) and 2 (completed). Reasons are private. Restricted rows include `privateOnly: true` and cannot be appealed. |
| POST /v1/me/reports/{id}/appeal | Send only `{"revision": 1}` using the revision from history. Returns 204 for the first eligible request by the author of a hidden reviewed report. Malformed requests return 400. Stale, duplicate, unowned and ineligible requests return 409. Refresh history if the response is lost. |
| DELETE /v1/me/reports/{id} | Withdraw one owned submission. Returns 204 on deletion and 404 for absent or unowned IDs. |
| DELETE /v1/me/reports | Delete all my reports |
| DELETE /v1/me | Delete my account and everything I own |
| GET /v1/reports?city&type&q&sort=new/top&before&limit | Visible feed. Default 20, maximum 50. Only `sort=new` pages with `nextCursor` passed as `before`. `sort=top` orders by confirmations. |
| GET /v1/reports/{id} | One visible report. Hidden and missing items return 404. |
| POST /v1/private-reports | Same input as below. Always hidden with comments off and a fresh alias. Requires 0.7.0. |
| POST /v1/reports | Create a publication-eligible report. Needs city, category, whenText, body (20 to 500). Optional office, amount, mediaId, commentsOpen, freshAlias and per-account requestId (a UUID for idempotent retries) |
| POST /v1/reports/{id}/confirm | "I saw this too". Once per account. Not on your own report |
| GET, POST /v1/reports/{id}/comments | Read up to 200 in ID order. Send `text` of 1–300 characters when comments are enabled. |
| POST /v1/reports/{id}/flag | Report abuse. Only unreviewed reports can be auto-hidden at the configured age and count thresholds |
| POST /v1/media (multipart "file") | Upload a JPEG. Returns mediaId, sha256 |
| GET /media/{id}.jpg | Public for visible reports only. Hidden photos require moderator access. Unattached photos are inaccessible. |
| GET /v1/alerts | Latest 50 alerts with text and createdAt. Android tracks read state locally. |
| GET /v1/stats | Totals, cities, categories, offices |
| GET /v1/stream | Server-sent events for `report` and `confirm` |
| GET /health | Public readiness check, HTTP 503 if database or storage is unavailable |
| GET /v1/release | Public Android version code and GitHub release tag |
| GET /admin/health | Authenticated database and photo storage status, deployment settings and update tag |
| GET /admin | Installable review desk. Manifest and icons are public static assets. |
| POST /admin/session | Requires `x-admin-key`. Returns an opaque token and lifetime in milliseconds. Limited to 10 requests per minute per IP. |
| DELETE /admin/session | Revokes the presented `x-admin-session` token. Returns 204 even when already invalid. |
| GET /admin/counts | Totals for needs review, second reviews, flagged and published. Counts overlap. Requires moderator access. |
| GET /admin/queue | Up to 25 rows by descending ID. Use show=todo, appeals, flagged, visible, restricted, hidden or all and before=ID. An optional id=ID narrows the selected view. Requires moderator access. |
| POST /admin/reports/{id} {revision, status 0-3, hidden 0/1, officialResponse, reason} | Desk sessions, production and Render test require the current revision. Hiding requires a private reason (privacy, details, duplicate, scope or safety). Omit reason when publishing or saving details. Saving details alone leaves a second review pending. Publication, hiding or banning the author closes it. Publication clears the reason. |
| POST /admin/reports/{id}/ban {revision} | Ban via report without disclosing the account ID. Desk sessions, production and Render test require the current revision. |
| POST /admin/users/{id}/ban | Ban the account and hide its reports. Requires the admin key. Desk sessions cannot use this direct account route. |

### Example submission

Use this fictional JSON with `POST /v1/reports` on your own 0.7.0 test instance. Generate a new UUID per new report. Keep it unchanged when retrying that report.

```json
{
  "city": "France (FR)",
  "category": "Public works",
  "whenText": "Not sure",
  "body": "Fictional test only. A clerk requested a fee without a receipt.",
  "amount": "EUR 250",
  "commentsOpen": false,
  "freshAlias": true,
  "requestId": "9bbdd403-efc4-4265-89a6-6f0170b5cb37"
}
```

A new submission returns 201. A valid retry for the same account and existing request ID returns the existing report with 200. A receipt does not imply publication. Check `GET /v1/me/reports` before resubmitting after a timeout.

Android starts with comments off and a fresh alias. On the ordinary route a direct API client must explicitly send `commentsOpen: false` and `freshAlias: true` for that behavior. Omitting the fields enables comments and reuses the account alias.

### Publication consent and AI intake

Check `GET /v1/places` for `privateReports: true`. Choose the route before uploading a photo. Never retry a private submission on the ordinary route. Both endpoints reject a `privateOnly` input field. Using an existing request ID across audiences returns 409. Legacy reports keep their previous behavior. A publication-eligible submission may be immediately public on a development server.

The admin queue includes `privateOnly`. For restricted rows submit only the current revision, `hidden: 1` and a private reason such as `recorded` using the report moderation endpoint. No public status, response or publication is allowed. The database enforces hidden visibility, closed comments and no appeal for these rows.

The [AI lead contract](AI_LEADS.md) covers optional `POST /v1/agent-leads`, moderator-only `GET /admin/leads` and `POST /admin/leads/{id}`. This inbox is independent of reports.

### Status, visibility and failures

The numeric status labels are 0 **In review**, 1 **Verified**, 2 **Sent to authority** and 3 **Action taken**. A status is a manual label. Changing it does not publish a report or notify an agency. Visibility is controlled by `hidden`. A public response can be up to 500 characters.

| Response | How the client should react |
| --- | --- |
| 400, 413, 415 | Check submitted fields, size and file type. |
| 401, 403 | Refresh an expired account token once when appropriate. Do not replace an account automatically. Check permissions on denial. |
| 404 | Treat the item as unavailable. Hidden and missing public items can look identical. |
| 409 | Refresh the queue or history before deciding whether to try again. |
| 429 | Wait before retrying. Shared networks can reach an IP limit together. |
| 500, 503 | Check readiness and any retry guidance. Verify the previous write before repeating it. |

Default limits include 600 requests per minute per IP, 90 per minute for admin data routes, 15 uploads per hour per account and 30 comments per hour per account. Some routes override the general limit. In-memory limits apply per server process.

### Area and money in 0.5.0

Keep the existing `city` field. Send `Delhi`, `Mumbai`, `Bengaluru`, `Bhopal`, `Kerala`, a catalog region such as `France (FR)`, or `Other city` for no specific area. The server accepts only listed choices. Region labels use ISO 3166-1 alpha-2 codes and English display names. The checked-in catalog keeps accepted names stable across runtime upgrades.

Omit unknown amounts. Indian area presets use whole rupees as digits. Regions use a supported currency code, one space and 1–9 ASCII digits, e.g. `EUR 250`. The unspecified area accepts either format for compatibility. On responses, currency-prefixed values appear in `reportedAmount` with `amount: null` so older clients cannot display them as rupees. Legacy rupees remain in `amount`. No currency conversion takes place.


## Storage, moderation and events

- [SQLite setup](../server/db.js) handles local schema updates. [PostgreSQL migrations](../server/migrations/) run at startup through the [store adapter](../server/store.js). The [snapshot importer](CLOUD.md#2-import-existing-data-once-if-available) handles one-time transfers separately. Timestamps use epoch milliseconds. Sequential report numbers can reveal approximate activity.
- Only the account that uploaded an unattached image can attach it. Public photo delivery checks report visibility on each request. Cleanup retries queued file deletions. A digest identifies the normalized bytes and cannot verify the underlying event.
- Moderators should follow the [review walkthrough](COMMUNITY.md#moderator-walkthrough). Visibility decisions clear flags. A report that was already reviewed can be flagged again but will not automatically disappear. The queue can contain the same report under multiple filters.
- The optional event stream emits `report` and `confirm` on the serving process. It sends a heartbeat every 25 seconds, closes at access-token expiry and caps concurrent streams at 500 per process. Clients should refresh the feed after reconnecting. Events have no durable replay. Android's **Alerts** inbox uses the stored alerts API.

## Self-hosted test server

The [deployment examples](../server/deploy/) target a single Linux host. Review them for your environment before use. Keep all test data fictional.

1. Use a dedicated unprivileged `jannetra` service account, Node.js 24 and Caddy. Install the server directory at `/opt/jannetra/server`. Install locked dependencies there with `npm ci --omit=dev` as an unprivileged user.
2. Prepare a private `.env` with `NODE_ENV=production`, distinct random secrets, `HOST=127.0.0.1`, `TRUST_PROXY=1` and `REVIEW_FIRST=1`. Allow the service to read its configuration and write its data. Check the Node path in [the systemd unit](../server/deploy/jannetra.service) before installing and enabling it.
3. Point a test domain at the host. Review [the Caddy example](../server/deploy/Caddyfile), replace the hostname and validate the configuration before reload. Keep the application port private. Restrict administration to a trusted access path with MFA. The example blocks public access to the admin page and its subpaths.
4. Check HTTPS, health and the catalog. Confirm public requests cannot reach the moderator interface. Run the [test flow](../START_HERE.md#verify-the-complete-flow) on a controlled instance.
5. The [backup example](../server/deploy/backup.sh) covers only the default local SQLite and uploads paths. Pause writes for a consistent pair, encrypt copies off-host and [rehearse restoration](CLOUD.md#rehearse-a-restore). Hosted databases and buckets require separate backups.

Before a public pilot, get qualified local advice on privacy, retention, defamation, content removal, preservation obligations and official requests. Complete the [public launch checks](COMMUNITY.md#public-launch-blockers).
