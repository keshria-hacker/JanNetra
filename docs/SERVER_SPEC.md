# JanNetra server: how everyone connects

Run `npm test` in `server/` for the API integration suite.
Use it to start, then move the same API to Postgres when you grow.

## 1. The picture

    Phone (Android app)  --HTTPS-->  API server  -->  Database (reports, comments, alerts)
         ^   anonymous account            |      -->  Photo storage (local or private Supabase bucket)
         |                                |      -->  Push (FCM topics per city) [phase 2]
         +---- live updates (SSE) --------+
                                          ^
          Your moderators --admin key-----+--> forward verified reports to authorities

Every phone talks to the same API. That is how all users see the same reports, confirmations and comments.

## 2. Run it and connect the app

See [Cloud setup](CLOUD.md) for PostgreSQL, photo storage, migrations, health checks and release notices.

See START_HERE.md. Settings live in `server/.env` (copy `.env.example`).

| Setting | Meaning | Default |
|---|---|---|
| PORT, HOST | Where it listens. Use HOST=127.0.0.1 behind Caddy | 8787, 127.0.0.1 |
| JWT_SECRET, ADMIN_KEY | Long random strings. Weak values are refused when NODE_ENV=production | none |
| REVIEW_FIRST | Hold new reports for explicit publication. Setting 0 enables immediate publication only outside production and Render test mode. Existing reports are unchanged. | 1 |
| TRUST_PROXY | 1 behind Caddy or nginx, so limits see each visitor's address | 0 |
| SIGNUPS_PER_HOUR | New accounts per IP. Indian mobile networks share IPs, so do not set it too low | 30 |
| REPORTS_PER_HOUR | Reports per account | 10 |
| FLAG_THRESHOLD, FLAG_MIN_AGE_HOURS | Flags needed to hide a report, and how old an account must be for its flag to count | 5, 24 |
| DB_FILE, UPLOAD_DIR | Where data is kept | ./jannetra.db, ./uploads |

## 3. Identity and anonymity

- First launch: `POST /v1/auth/anonymous`. The server makes a random UUID and a random name. No phone, email or name.
- Access token lasts 15 minutes. Refresh token rotates on every use and only its hash is stored. The token just used stays valid until the new one is used, so a dropped connection does not lose the account.
- Android 0.4.1 refreshes an expired access token and retries the original request once after successful renewal. If the refresh endpoint returns 401, the app pauses and offers a retry with the saved credentials. Starting over requires confirmation and retires the old client. It does not delete the old account on the server.
- A banned account gets 403. Access errors, rate limits and temporary outages do not trigger replacement accounts.
- "New name" changes the name on future posts. Android requests a new public alias by default for each report. Author replies use the report alias. New replies by other readers use a separate random name in each discussion. Earlier comments can still show an account alias. Public report and comment timestamps are rounded down to the UTC day. The database still links activity.
- Delete account removes the user and cascades to reports, comments, flags, alerts and photo files.
- Server logging is off. Do the same in your reverse proxy (`log { output discard }` in Caddy, `access_log off;` in nginx).
- Photos: the app re-encodes them, which removes EXIF (GPS, phone model). The server accepts JPEG up to 5 MiB and 16 megapixels, then normalizes and re-encodes it. The evidence hash describes the served bytes. Visual details can identify people. Unattached uploads expire after a day, with cleanup in batches every 15 minutes.

Honest limits: your host and anyone watching the network can still see IP addresses, and a person who loses their phone loses
the account (there is no recovery yet). Do not promise "100% anonymous". Android uses Keystore-backed token encryption and keeps new draft text in memory. Community data is readable by server operators.
Next steps: Play Integrity check in `/v1/auth/anonymous` (hook is marked in server.js), a 12-word recovery phrase.

## 4. API (all JSON, `Authorization: Bearer <accessToken>` except auth)

| Method and path | What it does |
|---|---|
| POST /v1/auth/anonymous | Create account. Returns userId, alias, accessToken, refreshToken |
| POST /v1/auth/refresh {refreshToken} | New tokens (old refresh token stops working) |
| GET /v1/me | alias, report count, confirmed count, trusted |
| POST /v1/me/alias | New random name |
| GET /v1/places | Public catalog of regions, currencies, categories and whenOptions. Use the exact wire values even when labels are translated. |
| GET /v1/me/reports | Latest 50 submissions for this account. Includes id, city, category, status, hidden, reviewed, revision, reason and appeal. Appeal values are 0 (unused), 1 (pending) and 2 (completed). Reasons are private. |
| POST /v1/me/reports/{id}/appeal | Send only `{"revision": 1}` using the revision from history. Returns 204 for the first eligible request by the author of a hidden reviewed report. Malformed requests return 400. Stale, duplicate, unowned and ineligible requests return 409. Refresh history if the response is lost. |
| DELETE /v1/me/reports/{id} | Withdraw one owned submission. Returns 204 on deletion and 404 for absent or unowned IDs. |
| DELETE /v1/me/reports | Delete all my reports |
| DELETE /v1/me | Delete my account and everything I own |
| GET /v1/reports?city&type&q&sort=new/top&before&limit | Feed. Returns items and nextCursor (a report id, pass it as `before`) |
| GET /v1/reports/{id} | One report |
| POST /v1/reports | Create. Needs city, category, whenText, body (20 to 500). Optional office, amount, mediaId, commentsOpen, freshAlias and per-account requestId (a UUID for idempotent retries) |
| POST /v1/reports/{id}/confirm | "I saw this too". Once per person. Not on your own report |
| GET, POST /v1/reports/{id}/comments | List, add (max 300 characters) |
| POST /v1/reports/{id}/flag | Report abuse. Enough flags from accounts older than a day hide it until a moderator decides |
| POST /v1/media (multipart "file") | Upload a JPEG. Returns mediaId, sha256 |
| GET /media/{id}.jpg | Public for visible reports only. Hidden photos require the admin key. Unattached photos are inaccessible. |
| GET /v1/alerts | My alerts |
| GET /v1/stats | Totals, cities, categories, offices |
| GET /v1/stream | Server-sent events: `report`, `confirm` |
| GET /health | Public readiness check, HTTP 503 if database or storage is unavailable |
| GET /v1/release | Public Android version code and GitHub release tag |
| GET /admin/health | Authenticated database and photo storage status, deployment settings and update tag |
| GET /admin | Moderation web page |
| GET /admin/counts | Totals for needs review, second reviews, flagged and published. Counts overlap. Requires x-admin-key. |
| GET /admin/queue | Up to 25 rows by descending ID. Use show=todo, appeals, flagged, visible, hidden or all and before=ID. An optional id=ID narrows the selected view. Requires x-admin-key. |
| POST /admin/reports/{id} {revision, status 0-3, hidden 0/1, officialResponse, reason} | Production and Render test require the current revision. Hiding requires a private reason (privacy, details, duplicate, scope or safety). Omit reason when publishing or saving details. Saving details alone leaves a second review pending. Publication, hiding or banning the author closes it. Publication clears the reason. |
| POST /admin/reports/{id}/ban | Ban via report without disclosing the account ID |
| POST /admin/users/{id}/ban | Ban and hide everything they posted |

Status values: 0 in review, 1 verified, 2 sent to authority, 3 action taken.
Errors are `{ "error": "code" }` with 400, 401, 403, 404, 415 or 429.

### Area and money in 0.5.0

Keep the existing `city` field. Send a supported Indian city, a catalog region such as `France (FR)`, or `Other city` for no specific area. The server accepts only listed choices. Region labels use ISO 3166-1 alpha-2 codes and English display names. The checked-in catalog keeps accepted names stable across runtime upgrades.

Omit unknown amounts. Indian city presets use whole rupees as digits. Regions use a supported currency code, one space and 1–9 ASCII digits, e.g. `EUR 250`. The unspecified area accepts either format for compatibility. On responses, currency-prefixed values appear in `reportedAmount` with `amount: null` so older clients cannot display them as rupees. Legacy rupees remain in `amount`. No currency conversion takes place.

## 5. Data

Tables: users, reports, confirmations, comments, flags, media, alerts (see `db.js`).
Moving to Postgres: same tables, `bigserial` ids, `timestamptz`, a GIN index on `to_tsvector(title || ' ' || body)` for search,
PostGIS later for "near me". Ids are sequential, which reveals volume but not people. Switch to random ids if that matters to you.

## 6. Moderation flow

1. New submissions are held privately by default. Your team opens `/admin` in a browser and enters the admin key.
2. Review the full text and photo. If safe to publish, select the appropriate status and Publish (hidden 0). Otherwise keep hidden. Saving details alone leaves visibility unchanged.
3. Forward: send it to the right office (email or portal), then set status 2.
4. Close: when the office replies, save the reply with `officialResponse` and set status 3.
5. Flags on unreviewed public reports trigger hiding once enough older accounts flag them. Review it, then restore or ban. A post you have reviewed is never auto-hidden again.
   Confirmations and flags can still be gamed by someone who prepares many accounts in advance. Treat them as hints, not proof.
6. Anyone named without proof: remove fast. Keep a short log of who decided what and why.
The built-in page is enough to start. PROMPTS.md, prompt 2 builds a fuller one with separate moderator logins and a decision history.

## 7. Live updates and push

- Now: pull to refresh, refresh on app open, and `/v1/stream` for events.
- Next: Firebase Cloud Messaging topics named `city_delhi`, `city_mumbai`. The app subscribes to cities the person follows.
  When a report is created, the server sends one message to its city topic. No personal data is needed.

## 8. Authorities

Start by hand: moderators email or file on the official portal. Later add a `forwards` table with the office email per city and category,
and a button in the dashboard that sends a formatted email and records the time. Always keep proof that it was sent.

## 9. Deploy on a VPS (Ubuntu)

1. Point a domain (for example api.yourname.in) at the server.
2. Install Node 22 and Caddy. `sudo useradd --system jannetra`
3. Copy `server/` to `/opt/jannetra/server`, then in it: `npm ci --omit=dev` and `cp .env.example .env`.
4. In `.env`: NODE_ENV=production, long JWT_SECRET and ADMIN_KEY, TRUST_PROXY=1, HOST=127.0.0.1.
   Make a secret with `node -e "console.log(require('crypto').randomBytes(32).toString('base64url'))"`.
5. `sudo chown -R jannetra /opt/jannetra`
6. `sudo cp deploy/jannetra.service /etc/systemd/system/ && sudo systemctl enable --now jannetra`
7. Put your domain in `deploy/Caddyfile`, copy it to `/etc/caddy/Caddyfile`, `sudo systemctl reload caddy`.
8. Firewall: open only 22, 80 and 443. Add `deploy/backup.sh` to cron and copy backups to another machine.
9. Check `https://your-domain/health` shows `{"ok":true}`. Restrict `/admin` and all its subpaths to a trusted network with MFA. The example Caddyfile blocks public admin access. Use a secure tunnel to the loopback service for moderation.

## 10. Before you launch (talk to a lawyer)

You run a platform where people publish allegations. Get advice on: the IT Rules 2021 duties of an intermediary (grievance officer,
takedown timelines), the Digital Personal Data Protection Act 2023 (notice, consent, erasure), defamation risk, and how you answer
government and court requests. Write a privacy policy that matches what the server really stores.
