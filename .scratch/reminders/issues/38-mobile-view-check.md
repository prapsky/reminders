# 38: mobile-view-check

Status: ready-for-agent
Worker: qateam
Blocked by: 09, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32
Requirements: None
Scenarios: None
Folders: backend/src/test/
Tests: the pages in a laptop browser at phone size

Stands in for tickets 35 and 36 for now (user, 2027-01-01). It does not prove them: the @real-phone scenarios stay not verified.

Done when:
- [ ] Create, change and delete work in Chrome with an Android phone profile and in Playwright WebKit with an iPhone profile
- [ ] No page scrolls sideways at 320, 390 and 430 px wide
- [ ] A notification arrives in Chrome on localhost with the site's tab closed
- [ ] The Home Screen guide shows for an iPhone profile in a browser tab
- [ ] With text at 200% on a 320 px wide screen, the list page does not widen and "New reminder" does not break letter by letter (found in the check of ticket 24)
