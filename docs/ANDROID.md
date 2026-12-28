# Testing JanNetra on Android

[Install the test APK](../README.md#install-on-your-phone) · [Test server setup](../START_HERE.md) · [Review a report](COMMUNITY.md#moderator-walkthrough)

**Use made-up details only.** These steps describe Android 0.7.0 and server 0.7.0. The test server can lose data. Report text, comments and visible photos can be copied and shared. No one should rely on a test submission for help.

## Try a complete report

Tap **Start** on the welcome screen. Choosing an area is optional. If you want help at any point, open **Guide** (the information icon on narrow screens). The guide explains who can read a report and how to find a decision.

On **Feed**, tap **New report**. Select **Public works** (or **Other** on an older server), choose **Today** and enter this example.

> In this fictional exercise, a clerk asked me for an extra fee to process a repair request and offered no receipt.

Tap **Continue to details**. Choose **No specific area** and skip the other fields. Tap **Review before sending**. For this publication exercise choose **Allow publication**. Check the text, confirm the privacy check and send once. Find the number in **Feed → My reports** or **You → My reports**. On a server with review enabled it should first be **Pending**. There is no guaranteed review time. To test publication yourself, use a [local server](../START_HERE.md#run-the-community-server) you control.

**A public report number is different from a web tracking code.** A number helps you find a report. It cannot recover your account. Keep [web form](WEB_FORM.md) codes private and use them only on the originating website.

## Choose what to share

- **Area** — Search for a country or territory by name or two-letter code, such as `FR`. Choose **No specific area** to leave it out. The app does not request GPS access. Change your choice under **You → Areas and following → Default report area**.
- **Money** — Leave the amount blank if it is unknown. Otherwise, tap **Include an amount**, check the currency and enter whole units. For example, enter `250` and choose `EUR` for 250 euros.
- **Time** — Choose **Earlier** for an older incident or **Not sure** if you cannot recall when it happened.

**Only seeing Indian cities?** The full list of 249 countries and territories requires Android and server versions 0.5.0 or later. The app keeps the original choices when it cannot load the list. Check **You → Connection and updates → Server connection**. The interface is available in English and Hindi.

## Send a test report

1. **What happened?** Tap **Report**. Choose a topic and time, then describe a fictional incident in 20–500 characters. **See a fictional example** shows a sample without changing your text.
2. **Add details** lets you include an area, office, amount or photo. All are optional. To include a sample photo, tap **Add a photo**. Choose **Cover private details**, drag over faces or number plates and tap **Apply to upload copy**. The original stays unchanged on your phone.
3. **Check your report** shows what a moderator can publish. Use **Edit description** or **Edit details** to make changes. Check the public name and comments settings. Wait for the photo preview, check for identifying details, tick the confirmation and tap **Send report**.

**Who can see this report?** Choose an audience before sending. Changing the audience clears your privacy confirmation.

- **Reviewers only** keeps the report and photo out of the public feed, even after review. Comments stay off and the server uses a fresh alias. A moderator can record an outcome. There is no appeal for publication. You can still withdraw. If the option is unavailable, stop and retry later. The server may be offline or older than 0.7.0.
- **Allow publication** lets moderators publish the full original and photo. Check the alias and comments settings. If the server allows immediate posting, anyone may see the submission as soon as you send it.

Neither choice hides your submission from server operators. Earlier submissions keep their existing rules. An older Android client cannot choose reviewers-only access.

**Interrupted?** Return to **Report** or tap **Continue** at the top of Feed. The app keeps the draft in memory. Closing the app process can erase it.

The server returns a report number when it accepts your submission. On the Render test configuration, a moderator must approve publication. Local development servers can disable review. If the connection drops before you see a number, check **My reports** before sending again.

## Track a report

- Tap **My reports** on the receipt or tap a numbered alert. Both open the matching status.
- In **You → My reports**, enter a number like `#42`, area or category. Filter the latest 50 submissions by **Pending**, **Public**, **Hidden** or **Reviewers only** when available. Older alerts can outlast a report.
- To find a public report, tap an area, category or office in **Explore**, or search **Feed** with words like `Delhi hospital`. Use **Filters** for status, saved items or photos. Searches run on your device. Tap **Load older reports** to search another page.

To remove a report, tap **Withdraw** and confirm. This removes the report and discussion and schedules the photo for deletion. People may still have copies they saved earlier.

### Find older reports and updates

- In **Alerts**, tap **Unread** to filter the latest 50 updates. Tap **Related alerts** to see more updates about the same report. You can mark a single alert, a thread or the entire inbox as read. Read status stays on this device.
- In **You → Saved**, older items may appear as numbers. Tap **Fetch** to check if a report is still public, or **Unsave** to remove the bookmark. You can also enter an exact number like `#42` in an unfiltered feed and tap **Fetch** if it is missing from the loaded results. Fetching sends that number to the server.

### Why was my report hidden?

On a compatible server, open **You → My reports → Hidden** to see the reviewer’s reason. If the report is eligible and you disagree, tap **Request another review** and confirm. Your report stays private while it returns to the queue. You can do this once per report. Check **Pending** for progress.

A second review can still result in publication of the original text and photo. If you included identifying details, consider withdrawing the report instead. JanNetra does not automatically file a complaint with an authority.

## Find your way around

| Tab | What you can do |
| --- | --- |
| **Feed** | Search public reports, filter by area or category and save reports. |
| **Explore** | Check public report counts by area, category and office. |
| **Report** | Write a report, prepare a photo and review both before sending. |
| **Alerts** | Filter unread updates, track reports and read related alerts. |
| **You** | Track reports, find saved items, follow areas and change privacy or display settings. |

## Reading and display options

- Open **You → Display and privacy** to choose a theme or enlarge the text. On wide screens the five tabs move to the side.
- In Feed, tap **Compact view** to hide the long previews and photos. Tap a report to read the full text, check its current status or save it. Tap **Show previews** to switch back.
- In Explore, choose **By area**, **By type** or **By office** and tap a row. Each bar compares a count with the largest count in that group. Groups with no data stay hidden.
- Search recognizes displayed area and topic labels as well as the original values. Try `अस्पताल` for Hospital on a phone set to Hindi. User-written descriptions stay in their original language.

[Preview the review screen](preview/review.png) · [Preview Hindi dark mode](preview/welcome-hi.png)

## Privacy

- JanNetra suggests a new public name for each report and leaves comments off by default. The service can still link activity to your account.
- Tap **Mask detected details** while writing a report or comment to cover possible phone numbers, IDs or email addresses. Check the result before posting. The tool can miss details or hide unrelated numbers.
- Voice input uses your phone’s speech service, which may send audio off the device. Avoid speaking personal details.
- **Copy my loaded reports** includes your report numbers and text from the loaded feed. Other apps may read your clipboard.
- Leave out names, addresses, phone numbers and identifying details. The app removes photo metadata, but people can still recognize what’s in the picture.
- Tap **Hide** to cover the app with a notes screen. Tap the **Notes** title three times to return. You can also block screenshots under **You → Display and privacy → Screen privacy**.

## Help and updates

**Is the app connected to Render?** Open **You → Connection and updates → Server connection**. The test build should show `jannetra-test.onrender.com`. Tap **Check connection** or **Try again**. The free server may take a minute to wake up. You can also open the [server health check](https://jannetra-test.onrender.com/health) in your browser.

**The server no longer recognizes my account.** Tap **Try again** first. Starting a new account discards local access to the old account, saved items and your draft. Old reports can remain on the server.

**How do I update?** Open **You → Connection and updates → App updates → Check GitHub for updates**. When a compatible [GitHub release](https://github.com/keshria-hacker/JanNetra/releases) is available, tap **Update** and confirm in Android. GitHub can see your IP address during checks and downloads. GitHub Actions builds do not appear here. A new server deployment does not change the app installed on your phone.

## If something goes wrong

| Symptom | What to check |
| --- | --- |
| The download asks me to sign in | GitHub requires an account to download a workflow artifact. Use the link in the [README](../README.md#install-on-your-phone). Never give JanNetra your GitHub password. |
| Android says the app conflicts with an existing package | Keep the installed copy. A test build may have a different signing key. Ask the maintainer for a compatible build before changing anything. |
| I see examples instead of shared reports | A build using bundled sample data has no community server. Check which build you installed. |
| Sending timed out | Wait for connectivity, refresh **My reports** and look for a receipt before trying again. |
| I lost the phone or cleared app storage | There is no account recovery by name, phone, report number or email. Starting fresh cannot restore old access. |
| My saved item disappeared | Check older bookmarks. A hidden or withdrawn report is no longer available through the public feed. |

## Share feedback safely

[Open a public issue](https://github.com/keshria-hacker/JanNetra/issues/new) only for ordinary bugs or suggestions. Include the app version, Android version, language, steps using invented details, expected result and actual result. Omit real reports, personal information, screenshots of the review queue, logs, keys and codes. For a sensitive concern, see the [private reporting guidance](../SECURITY.md).

## Design references

The layout draws on the [Android Reply sample](https://github.com/android/compose-samples/tree/main/Reply) for adaptive navigation, [GOV.UK question pages](https://design-system.service.gov.uk/patterns/question-pages/) for shorter forms and W3C guidance on [contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) and [touch targets](https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html). Physical device testing with TalkBack and large text remains part of [launch testing](COMMUNITY.md#acceptance-criteria).
