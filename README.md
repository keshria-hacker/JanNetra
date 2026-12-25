# JanNetra

JanNetra has two separate reporting paths. They have different databases and privacy properties. Test both with fictional information only until the deployment has been reviewed.

| Path | Who sees a submission | How to start |
| --- | --- | --- |
| Android community app | Moderators can read the entire report and photo. Publishing makes both publicly visible. | [Android and Node setup](START_HERE.md) |
| Private web form | The server sees plaintext during submission. Reviewers decrypt the stored report offline. Only a separate summary is published. | Follow the instructions below. |

[Set up a free, temporary Android test server](START_HERE.md#free-cloud-test-for-android) · Fictional data only.

## Community app and moderation

The Android app uses a pseudonymous account. A new alias per report is selected by default, and comments start off. Anyone with database access can link activity and read community reports. The moderation queue omits stable account IDs and aliases. A ban can still reveal links between posts through their disappearance. Never promise anonymity.

Run the Node service on a trusted host. Protect the entire admin path with a restricted network or an identity-aware proxy with MFA. The built-in shared key alone cannot identify individual moderators. Use separate random secrets for tokens and moderation. The panel forgets its key on lock, navigation or ten minutes of inactivity. Rotate any admin key previously used with a version that saved it to browser storage. See the [API and deployment guide](docs/SERVER_SPEC.md).

## Private web form

A text-only corruption reporting site built with Flask, SQLite and PyNaCl. Submissions are private. Reviewers publish a separate public summary from the command line. There is no public admin interface, attachment upload, JavaScript or third-party asset hosting.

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
