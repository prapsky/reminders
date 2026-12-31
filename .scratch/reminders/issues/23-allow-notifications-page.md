# 23: allow-notifications-page

Status: resolved
Worker: frontend
Blocked by: 17, 22
Requirements: FR-5.6
Scenarios: The phone cannot show notifications
Folders: frontend/
Tests: the page, through the user's actions

Ask after a tap, send the subscription after each sign-in, warn when refused or not supported.

Done when:
- [x] The site asks for permission, and warns the user if it is refused or not supported

## Answer

Commit `32fa7cd`, space under the card `7539af1`, scenario `c4a2e0c`. A real subscription was stored from desktop Chrome. Breaking the subscribing code on purpose makes a test fail in every place tried. qateam: PASS.
