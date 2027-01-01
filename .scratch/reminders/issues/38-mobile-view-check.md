# 38: mobile-view-check

Status: resolved
Worker: qateam
Blocked by: 09, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32
Requirements: None
Scenarios: None
Folders: backend/src/test/
Tests: the pages in a laptop browser at phone size

Stands in for tickets 35 and 36 for now (user, 2027-01-01). It does not prove them: the @real-phone scenarios stay not verified.

Done when:
- [x] Create, change and delete work in Chrome with an Android phone profile and in Playwright WebKit with an iPhone profile
- [x] No page scrolls sideways at 320, 390 and 430 px wide
- [x] A notification arrives in Chrome on localhost with the site's tab closed
- [x] The Home Screen guide shows for an iPhone profile in a browser tab
- [x] With text at 200% on a 320 px wide screen, the list page does not widen and "New reminder" does not break letter by letter (found in the check of ticket 24)

## Answer

qateam: PASS at `c2a3eac`, with Chrome 159 (Android profile) and Playwright WebKit 27.2 (iPhone profile) on the real built site and server. Layout fixed first in `c2a3eac`. Two reminders due at once arrived as two real notifications through Google's push service, 0.6 s after the minute, with the site's tab closed; a moved and a deleted reminder gave nothing.

Left: one example address splits inside the sign-up error at 200% text (ticket 42). To look at on a real iPhone (ticket 35): empty date and time fields show today's date and a time in grey, which can look filled in.
