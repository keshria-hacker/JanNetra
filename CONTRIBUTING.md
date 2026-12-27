# Contributing to JanNetra

Start with the [README](README.md). Use fictional submissions and sample images you have permission to share. For sensitive issues, follow [security guidance](SECURITY.md). To offer hosting credits or specialist time, see [project support](docs/SUPPORT.md).

## Report a bug

[Open a public issue](https://github.com/keshria-hacker/JanNetra/issues/new) with a short title and the following details.

- Which part you used, such as Android, the moderator panel, the web form or a guide
- App version, device or browser, language and whether you used local examples or a test service
- Steps using invented content, what you expected and what happened
- Whether the problem still occurs after a refresh or restart

Leave out real allegations, names, original media, logs, tokens, tracking codes and server settings. Never attach a database, environment file or signing key.

## Send a change

1. Choose a [task brief](docs/PROMPTS.md) or describe a specific improvement. For policy or privacy changes, explain who might be affected before implementation.
2. Start from the latest `main` on a new branch in your fork or authorized checkout. Follow [local setup](START_HERE.md). Keep changes focused and preserve existing data.
3. Test the affected components using the checks below. Explain any untested devices, environments or migration paths.
4. Open a pull request against `main`. Describe what changed for users, how to reproduce it, privacy implications and any rollout or rollback steps. Use only fictional examples in screenshots.

## Checks by component

| Change | Check |
| --- | --- |
| Android | In `android/`, run `bash gradlew :app:testDebugUnitTest :app:assembleDebug`. Use `gradlew.bat` on Windows. Check English and Hindi, large text, screen reader focus and error states. |
| API or moderation | In `server/`, run `npm ci` then `npm test`. For database changes, also run the [isolated PostgreSQL checks](docs/CLOUD.md#run-the-checks). Test both reporter and reviewer views. |
| Web form | In the separate [Python environment](docs/WEB_FORM.md#local-web-development), run `python -m pytest -q test_app.py` from the repository root. |
| Documentation | Run `git diff --check`. Preview Markdown on a narrow screen. Check links, UI labels and examples against the branch being documented. |

## Keep releases understandable

- Compare the [Android build settings](android/app/build.gradle.kts) and [server package](server/package.json) with the README and [changelog](CHANGELOG.md). Document older-client behavior.
- For a replacement test download, verify the workflow commit, file name, expiration, size and SHA-256. Update both links, the build reference and checksum together. Test APKs can have different signing keys.
- A merge, a Render deployment and a signed Android release are separate events. Check the [operations guide](docs/CLOUD.md) before announcing availability. Never publish a test build as a production upgrade.
