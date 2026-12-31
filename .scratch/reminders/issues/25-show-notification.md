# 25: show-notification

Status: resolved
Worker: frontend
Blocked by: 23
Requirements: FR-5.2, FR-5.3
Scenarios: None
Folders: frontend/
Tests: the service worker's push and click events

Service worker as in the contract's push message part.

Done when:
- [x] The phone shows the title, and the description if there is one

## Answer

Commit `abcdf1b`, one more check `f102de3`. Seen in desktop Chrome with test messages; a tap is proven by unit tests only. A tap brings an open tab to the front as it is, so that no half-written reminder is lost. qateam: PASS.
