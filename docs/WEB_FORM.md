# Test the separate web reporting form

[JanNetra](../README.md) also includes a separate [Flask site](../app.py) for text reports. It uses its own database and review process. Android moderators cannot see these reports in the Render panel.

The server receives the original text and encrypts it using PyNaCl before storage. A reviewer decrypts submissions offline and writes a separate public summary. Use fictional data during development.

## What a tester sees

1. On a test installation, visit `/report`. Choose a category, optionally enter a broad area of up to 80 characters and write 40–2,000 characters of fictional text. Review the consent statement and confirm before sending. There is no photo upload.
2. Save the 32-character tracking code privately. At `/track`, enter the code to check for **Awaiting review** or **Published**. Anyone with this code can check the status. If you lose it, an Android account or report number cannot recover it.
3. At `/register`, look for the reviewed title and summary after publication. A removed record no longer matches its code. The code alone cannot edit or remove a record.

| Question | Android community app | Flask website |
| --- | --- | --- |
| What can I submit? | Text of 20–500 characters and an optional photo | Text of 40–2,000 characters |
| How do I follow up? | Account history and numbered alerts | Private tracking code on the same site |
| What becomes public? | Approved original report and attached image | Reviewer-written title and summary with publication details |
| Who reviews it? | Authorized community moderators | Offline reviewer using a separate key |

Hosting the Android API on Render does not deploy this site. Use the [Android guide](ANDROID.md) for app questions. Both systems are under development and cannot guarantee anonymity.

## Local web development

Use Python 3.12 on Linux with SQLite 3.35+. Run these commands from the repository root. For synthetic data only, initialize a fresh development instance once.

```sh
python -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
python -m pytest -q test_app.py
export JAN_DATA="$(mktemp -d)"
python -m flask init "$(python -m flask keygen "$JAN_DATA/reviewer-dev.key")"
python -m gunicorn --bind 127.0.0.1:8000 app:app
```

Open [the local website](http://127.0.0.1:8000/) and try the steps above. Stop with **Ctrl+C**. The temporary directory and colocated key are for fictional local tests only. In the same shell, restart Gunicorn without reinitializing. In a new shell, reactivate the environment and point `JAN_DATA` to the same directory if it still exists. Never reuse the development key or database for real reports. If a local key is missing, use a new JAN_DATA directory and new key filename for a fresh development instance. Existing ciphertext requires the original key.

## Offline review and publication

For an isolated review exercise, generate a separate key **on a separate trusted review machine** with the same software installed. Run `python -m flask keygen /secure/reviewer.key`. Securely back up that private file. Transfer only the printed public hex to the server. Set JAN_DATA to a new, persistent directory owned by the dedicated service account with permissions 0700. Run `python -m flask init PUBLIC_HEX` as that account. Confirm the key fingerprint or full public hex over a trusted channel.

1. Make a consistent SQLite backup of reports.db using the SQLite backup API. Transfer it securely to an isolated reviewer directory. On that machine run `JAN_DATA=/secure/snapshot python -m flask review /secure/reviewer.key`. Output contains private data in JSON arrays of category, area and narrative. Keep it out of logs, shared terminals and clipboard services. Treat the text as untrusted.
2. Independently verify facts. Check for indirect identifiers and obtain editorial and legal review. On the server with the same JAN_DATA as the service, run `python -m flask publish NUMBER --topic Other`. Choose the appropriate category from --help. Enter only the cleared title and summary at the prompts. Publication clears the encrypted original from the active record.
3. To reject a submission or withdraw a publication use `python -m flask remove NUMBER`. Tracking then shows no match. Dispose of snapshots according to your retention policy. Deletion does not revoke copies or clear old backups.

### Check the local review cycle

With the temporary development directory still selected and a fictional submission saved, run `python -m flask review "$JAN_DATA/reviewer-dev.key"` in the same shell after stopping the test server. Note the internal number shown alongside the sample. Use that number with the publish command above. Restart Gunicorn and check the public register and private status independently. Remove the sample using the internal number and verify both pages again. Do not post the receipt or review output in an issue.

## Before public web use

This is an unaudited implementation. It cannot guarantee anonymity. A compromised server can capture submissions before encryption, change the public key or modify published content. Sealed boxes protect stored text against database disclosure when the private key stays separate. They do not authenticate reporters. Record order, ciphertext length and publication metadata remain observable. Network operators may see IP addresses. Tracking codes are random 128-bit bearer secrets stored as SHA-256 hashes.

- Set JAN_ORIGIN to the exact HTTPS origin without a path, e.g. https://reports.example.org. Bind Gunicorn only to 127.0.0.1:8000 on a dedicated trusted host. Use a single local TLS reverse proxy. Reject other hosts, redirect HTTP before serving content, overwrite Host with the canonical host, X-Forwarded-Proto with https and X-Real-IP with the actual client IP. Strip other incoming forwarding headers. Never expose Gunicorn directly. Verify TLS, origin checks and all forms through the real proxy.
- Disable access logs, request body logging, caching, analytics and error capture of personal data across the stack. Limit body size to 32 KiB and configure timeouts and abuse controls at the proxy. The application limits submissions to five and lookups to thirty per address per 15-minute window. Shared networks can reach these limits together. Address digests expire at window end and are purged on the next accepted-origin form request.
- Restrict shell and database access, require MFA for operators, encrypt disks and backups, test restoration, monitor disk usage, patch dependencies and arrange independent security review. SQLite targets a single host with modest traffic.
- Establish reviewer staffing, retention deadlines, corrections and takedown contacts, legal compliance, incident response and a privacy notice reflecting actual infrastructure before soliciting real reports. There is no automated retention or verification service.
