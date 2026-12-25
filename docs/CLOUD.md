# Keep community reports and photos across Render deployments

The Android API can use Supabase PostgreSQL and a private Supabase Storage bucket. The Flask site remains separate. The repository contains no project credentials. Until configured, the default Render test deployment still uses temporary SQLite and local files.

> **Before editing Render settings, merging or deploying**, decide whether any current data must survive. A free instance can lose its files on restart, including when you save an environment change. The new server cannot read a previous instance's filesystem after a deploy. If you need the data and cannot export it from the running instance, stop here and check with the hosting provider. There is no automatic recovery of lost files.

## 1. Prepare the destination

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

## 2. Import existing data once, if available

Skip this step for a new empty test project. For an existing instance, stop writes and use a **consistent SQLite backup** and matching uploads directory. A raw copy of an active SQLite file can miss WAL data. Keep an encrypted offline copy of both. Use the Android API database, not the Flask reports database.

On a trusted machine with the new code, Node 24 and a private environment file outside the repository containing the settings above, run from `server/`:

```sh
npm ci
node --env-file=/secure/cloud.env import-snapshot.js /secure/snapshot/jannetra.db /secure/snapshot/uploads
```

The importer reads the snapshot without changing it. It checks database integrity, verifies source and destination photo hashes, then imports accounts, photo records, reports, comments, alerts, flags and confirmations in one PostgreSQL transaction. It preserves IDs and advances identity sequences. Review the printed row counts before cutover.

The destination tables must be empty. Interrupted copies can leave private bucket objects. Retry with the same snapshot and bucket. Existing copies must match the source hash. Keep the source until you have verified the deployment. Never delete populated destination tables to force a retry.

## 3. Deploy and verify

- After securing any snapshot, configure the environment on the Render **web service**. Avoid triggering a deploy of the old SQLite-only code with new credentials. Deploy the new server code and settings together. A separate staging service can be used if your free quota permits it.
- At startup PostgreSQL runs pending files in `server/migrations/` under a transaction and advisory lock. Applied files are checksummed. Add a new numbered SQL file for later changes. Editing an applied file stops startup. A failed migration rolls back. This applies to schema upgrades, while the one-time SQLite import requires the snapshot in step 2.
- Check `/health`, then sign in at `/admin`. The panel should show **PostgreSQL connected** and **Supabase connected**. A successful health response alone does not confirm which providers are selected.
- Submit a fictional test report and a sample photo. Confirm the photo stays private until publication. Publish, restart the test service and check the same account, report and photo. Test removal as well.
- Keep review-first mode enabled. Before inviting real users, restrict the admin panel with individual accounts and MFA, complete a privacy review and test encrypted off-site backups of both the database and objects. The local backup script only covers local SQLite and files.

## Health and recovery

The running service checks the reports table and bucket privacy every minute. `GET /health` returns HTTP 503 on a failed check. Healthy checks can be reused for ten seconds. Render uses this path for health supervision. Authenticated `GET /admin/health` shows the latest database and storage results. The panel polls while unlocked and visible. State changes appear in server logs without report content or credentials.

The connection pool replaces disconnected clients. A failed object deletion remains queued in the database for retries every 15 minutes while running. Failed writes are not blindly replayed. Check the result before resubmitting. A paused or stopped service cannot run its own checks. Configure host notifications separately if you need off-site alerts. Neither health checks nor automatic restarts restore deleted data.

## Notify Android testers of an update

Version 0.4.0 (code 3) is the first client with a built-in downloader. Install it manually once. Version 0.3.0 can open a release page when the server announces a newer version. Updating a branch or rebuilding Render alone leaves installed apps unchanged.

### Publish a compatible APK

1. Increase both `versionCode` and `versionName` in `android/app/build.gradle.kts`. For example, the next build after 0.4.0 could use code `4` and version `0.4.1`.
2. Build for the same server and application ID. Use **Build → Generate Signed Bundle / APK** in Android Studio with the same private signing key for every release. Keep a secure backup outside Git. Choose a stable release key before onboarding real users. Never distribute CI debug artifacts as a production channel. Different GitHub runners can generate different debug keys.
3. Verify the signer with `apksigner verify --print-certs file.apk` and compare it with the previous release. Android cannot upgrade an install signed by a different key. Uninstalling can permanently lose account access, drafts and settings.
4. Create a public, stable [GitHub Release](https://github.com/keshria-hacker/JanNetra/releases) and mark it latest. For version 0.4.1 use tag `v0.4.1`. Attach exactly one matching APK per application ID. For `app.jannetra.cloudtest` use `JanNetra-Cloud-Test-0.4.1.apk` or `JanNetra-Cloud-Test.apk`. For `app.jannetra` use `JanNetra-0.4.1.apk` or `JanNetra.apk`. Wait for the GitHub API to show a SHA-256 digest. A GitHub Actions artifact by itself is insufficient.
5. Test **You → App updates → Check GitHub for updates** on an older compatible device. Tap **Update**, allow installs from JanNetra if Android asks, and confirm the installation. Verify the account survives and that the same release is no longer offered. You can revoke the install permission afterward.

### Choose how people hear about releases

By default the app asks its own server for `GET /v1/release`. To announce a published release, set `APK_VERSION_CODE` and `APK_RELEASE_TAG` together, for example `4` and `v0.4.1`. Leave both unset to disable server announcements. Secure any temporary Render data **before** changing settings because a restart can erase local files.

Users who enable **Check GitHub at startup** check the latest release directly instead of relying on server announcements. That setting is off by default. GitHub can see the device IP address on direct checks and downloads. The updater sends no JanNetra session token or report content. Downloads begin only after the user chooses **Update**.

The app accepts HTTPS requests to a short list of GitHub hosts. It checks the file size (up to 100 MiB), GitHub digest, package ID, version name, higher version code and matching signer set. Android performs its own installation checks. If verification fails, check the release tag, filename and signing certificate. Never uninstall just to bypass an update error.

## Run the checks

From `android/`, run `bash gradlew :app:testDebugUnitTest :app:assembleDebug` for the local policy, contact-warning and photo mask tests and the APK build.

From `server/`, run `npm ci` and `npm test`. This uses temporary SQLite databases and a simulated Storage API. For the PostgreSQL suite use a disposable local PostgreSQL cluster with the `tester` role allowed to create databases and connect to `postgres` on loopback. Run `TEST_PG_PORT=5432 npm test` with its actual port. The tests create and remove isolated databases. They exercise restart, repeated migrations, recovery after a terminated connection, rollback, snapshot import and concurrent retries. No hosted credentials are needed for these tests.
