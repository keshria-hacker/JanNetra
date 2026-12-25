# Prompts for other AI tools

Paste one prompt at a time into Claude, Claude Code, Cursor or ChatGPT. Attach the files named in brackets.
Each one works on its own. Test after every step before starting the next.

## 1. Production backend
Attach: SERVER_SPEC.md, server/server.js, server/db.js, server/test.js
> You are a senior backend engineer. Port this Node/Fastify/SQLite server to PostgreSQL without changing a single API route, field name or status code.
> Use bigserial ids, timestamptz, a full-text index for search, and a migration folder. Keep logging off for IP addresses. Keep every test in test.js passing against Postgres.
> Add a docker-compose file (api, postgres, caddy for HTTPS). Move photo storage behind an interface with a disk version and an S3/R2 version.
> Then list what you changed and what I must set in .env.

## 2. Moderator dashboard
Attach: SERVER_SPEC.md, server.js, public/admin.html
> There is a basic moderation page in server/public/admin.html. Replace it with a fuller dashboard using React and Vite, with a separate login and role for each moderator
> instead of one shared x-admin-key (change the server to match, with tests).
> Screens: queue (flagged first), report detail with photo and evidence fingerprint, buttons for Verify, Send to authority, Action taken, Hide, Restore, Ban author,
> a text box for the official response, and a history of decisions. Plain, calm design, keyboard shortcuts, works on a laptop. No tracking scripts.
> Show how to host it behind a VPN or IP allow-list.

## 3. Android speed audit
Attach: the android/ folder
> Audit this Jetpack Compose app for jank. Use the "perf" build type, Layout Inspector recomposition counts, and Macrobenchmark.
> Add a baseline profile with a Macrobenchmark module that covers: cold start, scrolling the feed, opening a report, typing in the report form.
> Report frame times before and after. Fix only what the numbers show. Explain each fix in one line.

## 4. Face and number plate blur
Attach: PhotoCleaner.kt, NewReport.kt
> Add on-device blur of faces and vehicle number plates to PhotoCleaner before the photo is saved. Use ML Kit Face Detection for faces and ML Kit text recognition
> for plate-like text. Blur with a strong pixelate, not a light blur. Run on a background thread, handle large images, and show a "Protecting your photo" state.
> Add a toggle so the person can turn blur off for a photo, with a clear warning. Write tests with sample images.

## 5. Push notifications by city
Attach: SERVER_SPEC.md (section 7), server.js, AppViewModel.kt
> Add Firebase Cloud Messaging. Server: send one message to the topic city_<slug> when a report is created, and one direct message to the author when a status changes.
> App: subscribe and unsubscribe topics when the person follows or unfollows a city or switches the alert settings. Handle Android 13 notification permission with a short explanation first.
> No personal data in any message. Show the full file changes and the Firebase setup steps.

## 6. Play Integrity and account safety
Attach: server.js, Net.kt
> Add Google Play Integrity checks to POST /v1/auth/anonymous so bots cannot mass-create accounts. App: request the token and send it in x-integrity-token.
> Server: verify it, reject failures with 403, and keep the check switchable by an environment variable for development.
> Also wrap the stored tokens with the Android Keystore. Explain what this does and does not protect.

## 7. Recovery phrase
Attach: server.js, Net.kt, You.kt
> Add optional account recovery with no phone number or email. At first launch the app creates a 12-word phrase on the device (BIP-39 word list).
> The server stores only a hash of a key derived from the phrase. On a new phone the person types the phrase and gets the same anonymous account back.
> Show the phrase once with a "write this down" screen. Do not log it, and block screenshots on that screen. Explain the risks in plain words.

## 8. Security review
Attach: the whole project and server/
> Act as an application security reviewer. Threat-model this app for these attackers: a corrupt official trying to unmask a reporter, a spammer, a person trying to defame someone,
> and someone who gets hold of a reporter's phone. List concrete attacks, rate them, and give the fix for each in code. Check OWASP MASVS items for Android and the OWASP API Top 10 for the server.
> Finish with a short list of the five things I must fix before launch.

## 9. Policies and Play Store
> I run an anonymous corruption-reporting app in India. Based on SERVER_SPEC.md (what the server stores), draft: a privacy policy, terms of use, a content and takedown policy,
> a grievance officer page, and the answers for the Google Play Data safety form. Be accurate to what is really stored. Use plain English and Hindi.
> Mark every place a lawyer must check. Also write the Play Store listing (title, short description, full description, 8 screenshot captions).

## 10. Design review
Attach: screenshots of every screen
> You are a senior mobile product designer. Review these screens of a civic app for Indian users on mid-range Android phones in sunlight, often one-handed.
> Check spacing, type scale, contrast (WCAG AA), touch target size (48dp), empty and error states, and how calm the app feels for someone who is nervous.
> Give a prioritised list of changes with exact dp and colour values, and a one-page design system I can follow.

## 11. More languages
Attach: app/src/main/res/values/strings.xml
> Translate this strings.xml into Bengali, Tamil, Telugu, Marathi, Gujarati, Kannada, Malayalam and Punjabi. Keep placeholders such as %1$d and %1$s exactly.
> Use simple everyday words that a first-time smartphone user understands, not formal government language. Return one strings.xml per language in a values-<code> folder.
> Add the new languages to res/xml/locales_config.xml. List any phrase you were unsure about.

## 12. Tests
Attach: the Android project and the server
> Write tests. Android: unit tests for AppViewModel filters and similar(), and Compose UI tests for onboarding, posting a report, confirming, and the Hide screen.
> Server: keep test.js, add tests for rate limits, banned users, 3-flag hiding and refresh-token reuse. Add a k6 script that simulates 500 people reading the feed
> and 20 posting per minute, and report the results.
