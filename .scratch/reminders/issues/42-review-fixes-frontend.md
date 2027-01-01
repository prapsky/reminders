# 42: review-fixes-frontend

Status: resolved
Worker: frontend
Blocked by: 38
Requirements: FR-1, FR-5, FR-6
Scenarios: None
Folders: frontend/
Tests: the pages with a fake API, in the existing test files

Fixes from the code review.

Done when:
- [x] Changing a reminder without touching date or time keeps its moment, also when the phone's time zone changed while the form was open. When date or time was changed, the zone at saving counts
- [x] The new-reminder form sends one `requestId` (CONTRACT.md) for as long as it is open, the same at every try, and another one for the next form
- [x] When the session ended while a page was open, the sign-in page says so in one sentence that a screen reader also hears; not at a normal first visit, and not after signing out or deleting the account
- [x] When no answer came to a delete, the message does not claim that the reminder is still there
- [x] The page after asking for a reset link says what to do when no email arrives, the same for every address
- [x] Links that look like buttons react to hover and press like buttons
- [x] An unknown address says "Page not found", and the list's busy label is `Loading…`
- [x] The example address in the sign-up error stays whole at 320 px with 200% text
- [x] Tests, types and lint pass
