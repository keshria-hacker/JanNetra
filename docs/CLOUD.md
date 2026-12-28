# Hosting, backups and Android updates

**Test deployments only.** Read the [launch requirements](COMMUNITY.md#public-launch-blockers) before planning real intake. For local development, use [Start here](../START_HERE.md).

The Android API can use Supabase PostgreSQL and a private Supabase Storage bucket. The Flask site remains separate. The repository contains no project credentials. Until configured, the default Render test deployment still uses temporary SQLite and local files.

> **Before editing Render settings, merging or deploying**, decide whether any current data must survive. A free instance can lose its files on restart, including when you save an environment change. The new server cannot read a previous instance's filesystem after a deploy. If you need the data and cannot export it from the running instance, stop here and check with the hosting provider. There is no automatic recovery of lost files.

## Match the server to the app

| Component | How to check it |
| --- | --- |
| Source | On [GitHub main](https://github.com/keshria-hacker/JanNetra/commits/main/), note the commit ID you intend to deploy. Check [server/package.json](../server/package.json) and the [Android build](../android/app/build.gradle.kts) at that revision. |
| Live API and panel | In the [Render dashboard](https://dashboard.render.com/), open the **web service**. Check its repository, branch and latest successful deploy in Events. Compare the commit ID. |
| Installed APK | In **You → Connection and updates → App updates**, check the version. In **You → Connection and updates → Server connection**, check the hostname. Rebuilding the server cannot replace an installed APK. |

Android 0.7.0 requires server 0.7.0 for reviewers-only reports and the updated admin desk. Older servers still handle publication-eligible reports. Before deploying, back up any test data worth keeping. Startup adds a report restriction and a separate AI inbox using migrations 004 and 005 on PostgreSQL and equivalent changes on SQLite. Keep AGENT_SOURCES unset for the shared test server. Check for `"privateReports":true` in `/v1/places` before testing the new option. Do not roll back to an older server with private cases or leads. It lacks the new review behavior and cleanup job.

The checked-in [Blueprint](../render.yaml) specifies `branch: development` for the web service. The branch containing a Blueprint and the branch its service builds can differ. Selecting a new Blueprint source alone will not change that line.

**For an existing deployment**, record the active commit and protect data before any change. If the service is Blueprint-managed, align the service branch in the controlling Blueprint with the intended revision and review the sync preview. For a manually managed service, check its branch in Settings. Verify the commit ID after deployment. Do not create a second service just to update the first one.

**For a new, disposable test**, check [Render Free limits](https://render.com/docs/free). Use a reviewed copy of the Blueprint with the service branch set to the branch containing the tested server code. In Render, choose **New → Blueprint**, connect the repository and select the branch containing that file. Confirm the preview shows only the intended free web service, no paid add-ons, disks or overages. Stop if the setup would incur charges.

The template uses `server/`, Node.js 24, `npm ci --omit=dev`, `node server.js` and health path `/health`. It generates separate secrets. Keep them in the web service's **Environment** settings. Only the HTTPS origin goes into the [test APK](../START_HERE.md#build-for-a-different-render-test-service). A new hostname requires a matching build.

### Verify a test deployment

1. On the expected hostname, check [health](https://jannetra-test.onrender.com/health) and [reporting options](https://jannetra-test.onrender.com/v1/places). These links target the shared test host. Substitute your own hostname if different. A sleeping service may take time to respond.
2. With `RENDER_TEST=1`, health should include `"ok":true` and `"service":"jannetra-test"`. A healthy response does not report a commit or guarantee persistence. The 0.5.0 catalog has 249 regions and 162 currency codes. A missing catalog warrants checking the hostname, deployment revision and routing.
3. Open `/admin` on a trusted device and open **Status** or **Connected** to see the [server checks](ADMIN.md#if-something-goes-wrong). Verify review-first mode, database, storage and update settings. Use the [fictional pilot](COMMUNITY.md#pilot-walkthrough) before sharing a build.

## Persistent storage

Skip the following migration steps if your test data is disposable and you use only the default SQLite setup. For a durable setup, the production server requires private object storage with PostgreSQL. A database alone will not preserve images.

### 1. Prepare the destination

1. In [Supabase](https://supabase.com/dashboard), create a dedicated **Free** project. Check [current limits](https://supabase.com/pricing), project pausing rules and storage quotas. Stay within the free allowance and decline paid upgrades. Free hosting does not guarantee permanent retention or continuous availability.
2. Under Storage, create a **private** bucket called `jannetra`. Keep public access off. Do not grant browser or Android clients direct access to its objects. Use a dedicated project because a server secret has elevated permissions.
3. Under Connect, select the **session pooler** connection string (typically port 5432) or a direct connection with working IPv6. Use a URL-encoded database password. Transaction pooling is incompatible with the session search path. The database user must be able to create the private `jannetra` schema, tables, indexes and triggers. Keep that schema out of Supabase's exposed API schemas.
4. Prepare these settings in a secret manager. Enter them in Render only after securing any old files. Keep the current `JWT_SECRET` and `ADMIN_KEY`. Never commit secrets or send them in chat.

| Render environment setting | Value |
| --- | --- |
| `REQUIRE_CLOUD` | `1` to prevent startup with missing cloud settings |
| `DATABASE_URL` | PostgreSQL URL from Connect. Remote connections require TLS with certificate verification. URI query options are ignored. |
| `PG_CA_CERT` | Optional trusted database CA certificate from the provider, in PEM format, if needed for certificate verification |
| `SUPABASE_URL` | Project origin such as `https://PROJECTREF.supabase.co`, using the actual lowercase reference |
| `SUPABASE_SERVICE_ROLE_KEY` | Backend-only Supabase secret key or legacy service role key. Never ship this with the APK. |
| `SUPABASE_BUCKET` | `jannetra` by default |

### 2. Import existing data once, if available

Skip this step for a new empty test project. For an existing instance, stop writes and use a **consistent SQLite backup** and matching uploads directory. A raw copy of an active SQLite file can miss WAL data. Keep an encrypted offline copy of both. Use the Android API database, not the Flask reports database.

On a trusted machine with the new code, Node 24 and a private environment file outside the repository containing the settings above, run from `server/`:

```sh
npm ci
node --env-file=/secure/cloud.env import-snapshot.js /secure/snapshot/jannetra.db /secure/snapshot/uploads
```

The importer reads the snapshot without changing it. It checks database integrity, verifies source and destination photo hashes, then imports accounts, photo records, reports, comments, alerts, flags and confirmations in one PostgreSQL transaction. It preserves IDs and advances identity sequences. Review the printed row counts before cutover.

The destination tables must be empty. Interrupted copies can leave private bucket objects. Retry with the same snapshot and bucket. Existing copies must match the source hash. Keep the source until you have verified the deployment. Never delete populated destination tables to force a retry.

### 3. Deploy and verify

- After securing any snapshot, configure the environment on the Render **web service**. Avoid triggering a deploy of the old SQLite-only code with new credentials. Deploy the new server code and settings together. A separate staging service can be used if your free quota permits it.
- At startup PostgreSQL runs pending files in `server/migrations/` under a transaction and advisory lock. Applied files are checksummed. Add a new numbered SQL file for later changes. Editing an applied file stops startup. A failed migration rolls back. This applies to schema upgrades, while the one-time SQLite import requires the snapshot in step 2.
- Check `/health`, then sign in at `/admin`. Open the server checks. The panel should show **PostgreSQL connected** and **Supabase connected**. A successful health response alone does not confirm which providers are selected.
- Submit a fictional test report and a sample photo. Confirm the photo stays private until publication. Publish, restart the test service and check the same account, report and photo. Test removal as well.
- Keep review-first mode enabled. Before inviting real users, restrict the admin panel with individual accounts and MFA, complete a privacy review and test encrypted off-site backups of both the database and objects. The local backup script only covers local SQLite and files.

## Health and recovery

The running service checks the reports table and either local directory access or private bucket configuration every minute. `GET /health` returns HTTP 503 on a failed check. Healthy checks can be reused for ten seconds. Render uses this path for health supervision. Authenticated `GET /admin/health` shows the latest database and storage results. The panel polls while unlocked and visible. State changes appear in server logs without report content or credentials.

The connection pool replaces disconnected clients. A failed object deletion remains queued in the database for retries every 15 minutes while running. Failed writes are not blindly replayed. Check the result before resubmitting. A paused or stopped service cannot run its own checks. Configure host notifications separately if you need off-site alerts. Neither health checks nor automatic restarts restore deleted data.

### Rehearse a restore

Use a separate restricted environment. Pause writes to capture a consistent database snapshot and the matching set of private files. Encrypt both, restrict access and set an expiry date. Restore both to isolated destinations with test credentials. Check counts, a known fictional report, its image hash, a hidden image and a withdrawal. Record the recovery time and unresolved gaps without recording submissions. Remove the drill copies when finished.

If a deployment fails, pause intake, check the last successful commit, database connectivity, storage permissions and migration checksums. Avoid switching back to empty local storage or deploying an older server against a newer schema without a compatibility test. Test the recovery procedure on a copy first.

## Notify Android testers of an update

Android **0.7.0** has version code **10**. The [README download](../README.md#install-on-your-phone) is a temporary debug-signed workflow artifact. It does not appear in the in-app release feed. Only proceed with publication after the owner approves a signed release. The following example uses a hypothetical **0.7.1** with code **11**.

### Publish a compatible APK

1. Increase both `versionCode` and `versionName` in `android/app/build.gradle.kts`. For example, use code `11` and version `0.7.1` if both are still higher than all prior releases.
2. Build for the same server and application ID. Use **Build → Generate Signed Bundle / APK** in Android Studio with the same private signing key for every release. Keep a secure backup outside Git. Choose a stable release key before onboarding real users. Never distribute CI debug artifacts as a production channel. Different GitHub runners can generate different debug keys.
3. Verify the signer with `apksigner verify --print-certs file.apk` and compare it with the previous release. Android cannot upgrade an install signed by a different key. Uninstalling can permanently lose account access, drafts and settings.
4. Create a public, stable [GitHub Release](https://github.com/keshria-hacker/JanNetra/releases) and mark it latest. For version 0.7.1 use tag `v0.7.1`. Attach exactly one matching APK per application ID. For `app.jannetra.cloudtest` use `JanNetra-Cloud-Test-0.7.1.apk` or `JanNetra-Cloud-Test.apk`. For `app.jannetra` use `JanNetra-0.7.1.apk` or `JanNetra.apk`. Wait for the GitHub API to show a SHA-256 digest. A GitHub Actions artifact by itself is insufficient.
5. Test **You → Connection and updates → App updates → Check GitHub for updates** on an older compatible device. Tap **Update**, allow installs from JanNetra if Android asks, and confirm the installation. Verify the account survives and that the same release is no longer offered. You can revoke the install permission afterward.

### Choose how people hear about releases

By default the app asks its own server for `GET /v1/release`. To announce a published release, set `APK_VERSION_CODE` and `APK_RELEASE_TAG` together, for example `11` and `v0.7.1`. Leave both unset to disable server announcements. Secure any temporary Render data **before** changing settings because a restart can erase local files.

Users who enable **Check GitHub at startup** check the latest release directly instead of relying on server announcements. That setting is off by default. GitHub can see the device IP address on direct checks and downloads. The updater sends no JanNetra session token or report content. Downloads begin only after the user chooses **Update**.

The app accepts HTTPS requests to a short list of GitHub hosts. It checks the file size (up to 100 MiB), GitHub digest, package ID, version name, higher version code and matching signer set. Android performs its own installation checks. If verification fails, check the release tag, filename and signing certificate. Never uninstall just to bypass an update error.

## Run the checks

From `android/`, run `bash gradlew :app:testDebugUnitTest :app:assembleDebug` for the APK build and unit tests covering update checks, privacy, area selection, amounts, search, alerts and repository behavior. Follow up with a physical-device install and upgrade test.

From `server/`, run `npm ci` and `npm test`. This uses temporary SQLite databases and a simulated Storage API. For the PostgreSQL suite use a disposable local PostgreSQL cluster with the `tester` role allowed to create databases and connect to `postgres` on loopback. Run `TEST_PG_PORT=5432 npm test` with its actual port. The tests create and remove isolated databases. They exercise restart, repeated migrations, recovery after a terminated connection, rollback, snapshot import and concurrent retries. No hosted credentials are needed for these tests.
