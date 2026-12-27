# Contributor task briefs

These tasks describe proposed work after Android 0.6.0 and server 0.5.0. They can be used as issue drafts or prompts for a coding assistant. Start with the [contribution guide](../CONTRIBUTING.md) and [public launch requirements](COMMUNITY.md#public-launch-blockers). Use a local checkout and fictional fixtures. Never paste secrets, private reports, database snapshots or real photos into a tool.

## 1. Individual moderator access

The current [panel](../server/public/admin.js) uses a shared admin key. Design individual accounts, MFA, restricted roles and revocation for [all moderation endpoints](SERVER_SPEC.md#api-routes), including hidden photos. Document the transition away from the shared key and recovery for a locked-out operator.

**Acceptance check** — Two reviewers can work independently. Removing one ends their access without interrupting the other. An operator can audit a decision without copying the report narrative or image.

## 2. Recovery drills

PostgreSQL, private object storage and the snapshot importer already exist. Use [the recovery guide](CLOUD.md#rehearse-a-restore) and [durability tests](../server/durability.test.js) to design a repeatable drill for a test database and matching photo store.

**Acceptance check** — Restore an isolated synthetic account with one published report, one hidden photo and one pending appeal. Verify visibility, photo hashes and retry behavior after a storage interruption. Record duration and cleanup steps without credentials.

## 3. Corrections and urgent removals

An author can withdraw a report or request a second review after a hidden decision. Design a separate confidential route for someone mentioned in a published report. Specify who receives the request, what minimum data is needed and how the requester can track a response.

**Acceptance check** — A person without the author's phone can request review without creating a public comment. A reviewer can limit exposure, document a decision and route an appeal to another person.

## 4. Safer comments and photos

The Android editor already supports manual photo masking. Test a synthetic image containing a mock address and number plate. Review comment visibility and propose how moderators could handle identifying replies.

**Acceptance check** — Verify the masked upload at full size, check the original remains unchanged and confirm a withdrawn photo stops loading. Include a closed-comment report. Never claim that masking can detect every identifier.

## 5. Accessibility and language

Walk through the [fictional report](ANDROID.md#try-a-complete-report) in English and Hindi using large text and TalkBack. Check area search, amount entry, photo review, status changes and error recovery. Separate translated labels from stored API values.

**Acceptance check** — A tester can submit, locate and withdraw an example without relying on color or clipped text. Confirm that switching locale does not change the submitted area or currency. Ask a fluent reviewer to check safety guidance before adding another language.

## 6. Slow connections and performance

Compare cold start, scrolling and photo review on a lower-memory phone using the minified performance build. Test a sleeping host, airplane mode and a dropped response after submission. Keep measurements local and exclude report content.

**Acceptance check** — Record device, build, repeat count and timings before and after the change. The user sees a clear retry path, keeps their draft while the process survives and can detect an already accepted submission.

## 7. Release continuity

Follow the [Android release guide](CLOUD.md#notify-android-testers-of-an-update) with locally signed test packages. Test the same package and key across two version codes. Keep keys out of Git. Do not publish a release during this exercise.

**Acceptance check** — A compatible update preserves a fictional account. The updater rejects the wrong signer, package, digest and older code. The help text explains why uninstalling can lose access.

## 8. Privacy and readiness review

Trace what each component collects, who can read it and what happens on withdrawal, account deletion and backup expiry. Check the Android service and [web form](WEB_FORM.md) independently. Identify operational claims that require evidence from a hosting provider, a qualified adviser or an independent reviewer.

**Acceptance check** — Document each gap, the affected users, a responsible role and the evidence needed to close it. Keep sensitive findings out of public issues. Follow [security guidance](../SECURITY.md).
