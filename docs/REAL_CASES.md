# What it would take to handle real cases

**JanNetra is still a test service. Use fictional material only.** A report could identify its author, expose a witness or falsely implicate someone. Operators can read submissions, and the free Render test host can lose them. Do not depend on it for help, legal deadlines or preservation of evidence.

JanNetra is an independent, open-source public-interest project. A useful first service would help a local community raise concerns about public services, understand what happens next and correct mistakes safely. Start with one region, a trusted local partner, a language the reviewers cover and a small set of case types. Expand only after measuring harm and response quality.

## What we learned from other projects

This is a review of published documentation and integration tests. It does not establish equivalent security, legal compliance or user outcomes. The links point to the specific source revisions reviewed.

| Source | Relevant observation | Decision for JanNetra |
| --- | --- | --- |
| [SecureDrop source workflow](https://github.com/freedomofpress/securedrop-docs/blob/e713bd3797c23bbcc6a777f23d3b1b311104ddfe/docs/source/source.rst#L4-L18) | People can return for replies. The project distinguishes a workflow demonstration from safety guidance for a source. | Make the audience explicit before sending. In 0.7.0 reporters can follow a private decision. Future follow-up needs a separate security review. Never describe JanNetra as equivalent source protection. |
| [GlobaLeaks recipient guide](https://github.com/globaleaks/GlobaLeaks/blob/a7ff13265acec5d3384cad98318cb1983812e78e/documentation/user/recipient/index.rst#L25-L27), [reminders](https://github.com/globaleaks/GlobaLeaks/blob/a7ff13265acec5d3384cad98318cb1983812e78e/documentation/user/recipient/index.rst#L69-L71) and [retention](https://github.com/globaleaks/GlobaLeaks/blob/a7ff13265acec5d3384cad98318cb1983812e78e/documentation/user/recipient/index.rst#L138-L142) | Reviewers can sort by status and expiry, set reminders and manage retention. | Separate the AI queue, show oldest first and expire leads. Human reports still need assigned reviewers, overdue reminders and enforceable deletion schedules. |
| [Ushahidi status integration tests](https://github.com/ushahidi/platform/blob/908f242de8759faed6341c05ba8031293653008a/tests/Integration/v5/posts/status.v5.feature#L4-L21) | A moderator can update the state of a post without submitting the full body again. | Use narrow, revision-checked decisions. A private outcome cannot change the original text or publish the case. |
| [OWASP on excessive agency](https://github.com/OWASP/www-project-top-10-for-large-language-model-applications/blob/99f4395589bdbd120ae961f9cd179e79d7f9b27f/2_0_vulns/LLM06_ExcessiveAgency.md#L64-L82) | Limit tool permissions, enforce authorization outside the model and require human approval for consequential actions. | The optional AI credential can submit only. A human checks the original source. No automatic publication, referral, attachment or link fetching. |

## Rehearse a case from start to finish

Use an isolated test instance and separate test accounts. The public demo is unsuitable for a confidential exercise.

1. **Intake.** A fictional office asks for a second fee without a receipt. Omit names, exact location and photos. Choose **Reviewers only**. If unavailable, stop. Keep the returned number and check **My reports**. The number alone does not unlock an account.
2. **Triage.** The reviewer checks for identifying clues, conflicts of interest, immediate risk and whether the issue is in scope. Use **Record outcome**. A reviewer marking it recorded confirms only that someone reviewed it. There is no automatic referral.
3. **Verify the boundary.** A different test account should find no story, comments, photo or change in public counts. The author should see a private status and be able to withdraw. Rehearse a lost connection and a repeated submission.
4. **Challenge the facts.** Separately, a fictional budget lists twelve benches while an appendix lists ten. An [AI lead](AI_LEADS.md) should preserve that discrepancy and a possible explanation. A reviewer must check amendments, dates, units and the original publication. Two agents quoting one document still represent one source.
5. **Practice correction.** Use a separate fictional report with publication allowed. Ask another reviewer to find an identifying clue, hide the report and verify its photo stops loading. Rehearse a challenge from an affected person. Outside copies may survive removal.

## Conditions for a limited pilot

Before accepting even a small number of real cases, publish evidence for each item below. The suggested roles describe responsibilities the project still needs to fill.

| Owner | Required evidence |
| --- | --- |
| Community partner | Public scope, supported languages, safe contact for complaints, named duty coverage and a tested way to pause intake. Give people alternative official or specialist channels when JanNetra cannot help. |
| Safety and legal advisers | A regional assessment of retaliation, privacy, defamation, minors, disclosure obligations and legal requests. Review consent separately for intake, sharing and publication. Set a process for conflicts, urgent removal, corrections and independent appeals. |
| Security lead | Independent threat assessment covering device loss, operator access, provider logs, abusive submissions and malicious uploads. Replace the shared admin key with individual accounts, MFA, least privilege, revocation and a minimal audit trail. Review encryption and key custody. Test a signed Android upgrade. |
| Operations lead | Private durable storage, separate encrypted backups, monitored health and a timed restore exercise covering photos and deletions. Demonstrate report, photo, alert, log and backup expiry. Ensure a restore cannot bring back withdrawn material. |
| Editorial lead | Begin with private intake. Disable public posting and legacy public submission paths for that pilot until a separately approved, redacted summary workflow exists. Require independent corroboration, a safety assessment and a second reviewer before any publication. The Android service can currently publish full originals when allowed. |
| Reviewer team | A private follow-up channel with no contact information required, verified referral partners, a workload limit, training and rehearsals for fabricated material, duplicates, stalled cases, translation mistakes and appeals. No referral without appropriate authority and separate consent. |

**Pause the pilot** after an unintended disclosure, an access-control failure, a failed restore or loss of review coverage. Protect affected people, restrict access, follow the incident plan, check notification duties and verify the fix independently before resuming. Keep case contents out of public issues and incident write-ups.

## Measure benefit without collecting more identities

Track time to first human review, age of the oldest unresolved case, withdrawals completed, correction time, appeals that change a decision and referrals acknowledged with consent. For AI leads, measure missing sources, duplicates, false positives and reviewer time per useful lead. Publish aggregated results only when groups are large enough to protect people. Avoid location breakdowns for small communities.

Recruit volunteer reviewers, translators and maintainers through [contributions](../CONTRIBUTING.md). Seek [funding](SUPPORT.md) for operations and independent review. A public-interest governance policy should prohibit sale of reports, ads based on allegations, paid priority, donor influence over cases and model training on submissions. Open source refers to the software. Case records must stay outside public repositories.

[Launch checklist](COMMUNITY.md#public-launch-blockers) · [Security limits](../SECURITY.md) · [Admin guide](ADMIN.md)
