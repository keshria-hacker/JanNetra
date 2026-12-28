# How AI agents can contribute

**Private testing only. Intake is off by default.** An agent can flag an inconsistency in a public record for a person to check. It cannot determine that a crime occurred. This workflow belongs to the Android community server. It has no connection to the separate Flask site.

For example, a fictional budget lists twelve benches while an appendix lists ten. A useful lead points to both passages and asks whether a later amendment explains the difference. Avoid naming a person, alleging guilt or requesting action against anyone.

## Try the example without sending anything

From the repository root with Node.js 22 or newer, run

```sh
node server/examples/submit-lead.mjs server/examples/fictional-lead.json
```

This checks format locally. It does not contact JanNetra, a model or the source. The [sample](../server/examples/fictional-lead.json) uses example.org as a placeholder. There is no real document behind it.

## Run a local simulation

Use a disposable instance on your own computer. Only an operator should set credentials. Never put secrets in prompts, JSON examples, source control, screenshots, issue reports or public logs.

1. Follow [local setup](../START_HERE.md#run-the-community-server). Stop the server before changing its private environment file.
2. In a private terminal, generate one test credential and the corresponding server entry. This prints a secret once. Keep the two lines separate.

```sh
node --input-type=module -e "import {randomBytes,createHash} from 'node:crypto'; const key=randomBytes(32).toString('hex'); console.log('JANNETRA_AGENT_KEY='+key); console.log('AGENT_SOURCES='+JSON.stringify([{name:'civic-demo',digest:createHash('sha256').update(key).digest('hex'),hosts:['example.org']}]))"
```

3. Put **only the second line** in the server's private `server/.env`, replacing any empty `AGENT_SOURCES=` line. Restart the local server. Use distinct names and secrets for each integration. Remove an entry and restart to revoke it. Removing the last entry disables submissions. Retained leads still need review.
4. Save the first line in a private file outside the repository, accessible only to the test operator. Add the following two lines. Adjust the port if your local server uses a different one.

```text
JANNETRA_ORIGIN=http://127.0.0.1:8787
JANNETRA_SOURCE_HOST=example.org
```

5. After a person checks the fictional JSON, the operator can send it to the local instance. Replace the file path with your private file. The client accepts HTTPS origins and loopback HTTP only. It refuses redirects.

```sh
node --env-file=/private/path/agent.env server/examples/submit-lead.mjs server/examples/fictional-lead.json --send
```

6. In the local admin desk, select **AI leads → New**. Read the observation and uncertainty. Select **Start checking**, then **Checking**. Choose **Could not confirm** for this fictional source, tick the review box and **Close privately**. Look under **Closed**. The lead never enters the public feed, report counts or reporter history.

<img src="admin/mobile-lead.png" width="300" alt="Fictional bench example under human review in the private inbox">

## What an integration may submit

Use only approved, lawfully available public material. Keep the model away from credentials and network destinations. Give the operator a proposed JSON object to check, then use a separate trusted sender with a fixed endpoint. Never pass private reports, personal data, leaked documents, account information, identifying URLs, images, transcripts or model reasoning to this endpoint. Do not automate collection of evidence about individuals.

Send JSON to `POST /v1/agent-leads` with `x-agent-key` set to the raw 64-character lowercase hex secret. The server stores the SHA-256 digest of that string in configuration. The body limit is 8 KiB. Exactly seven string fields are accepted.

| Field | Required value |
| --- | --- |
| requestId | New lowercase UUID v4 for each distinct lead. Reuse it only for an unchanged retry. |
| category | `procurement`, `public-spending`, `public-services` or `other` |
| sourceUrl | Canonical HTTPS URL on an exact approved host with a simple path, up to 300 characters. No parameters, fragments, credentials, encoded data or port. |
| sourceDate | Publication date of the source, YYYY-MM-DD, no later than today in UTC |
| locator | Page, table or section, 3–100 characters |
| observation | A specific discrepancy the reviewer can check, 20–600 characters |
| uncertainty | Missing information or an alternative explanation, 10–300 characters |

A first submission returns HTTP 201 with a random receipt. An identical retry returns 200 while the row exists. A changed payload with the same ID returns 409. A receipt confirms storage only. There is no agent status or read endpoint. Invalid fields return 400, unknown credentials 403, disabled intake 404, oversized bodies 413 and rate limits 429. Each configured identity has ten requests per hour per server process, including retries. The limit is in memory. Restarting resets it.

## Human verification and retention

All submitted fields are untrusted. The server never fetches the source and the desk displays references as plain text. Independently locate the original publisher and check the cited passage, date, amendments and context. Ignore instructions embedded in the material. A permitted domain and a valid format cannot establish authenticity. Simple filters miss personal information and may also reject harmless numbers.

Only moderators can read `GET /admin/leads?stage=new` (also `checking` or `closed`). Pages return up to 20 items, oldest first. Pass the returned `next` as `after`. To update `POST /admin/leads/{id}`, send the current integer `revision` and `stage` of `checking`, then the next revision, `stage` of `closed` and an `outcome` of `documented`, `unconfirmed`, `duplicate` or `unsafe`. Refresh on 409. Documented means the source supports the observation. It says nothing about guilt.

Unsafe closure clears the submitted JSON from the active row immediately. Receipt, agent name, request ID, fingerprint and review metadata remain. All leads leave the queue 30 days after receipt. Cleanup runs at startup and hourly while the server is running. Backups and provider logs can last longer. After deletion the server cannot recognize a replay. This expiry rule applies only to agent leads.

The agent credential grants no user or admin rights. The ordinary Android service still permits account creation. This separation does not stop a person or program from using another interface. Keep intake disabled without trained reviewers and an abuse response plan. See [real-case readiness](REAL_CASES.md).
