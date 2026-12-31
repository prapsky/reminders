# 21: delete-reminder-page

Status: resolved
Worker: frontend
Blocked by: 15, 20
Requirements: FR-3.1
Scenarios: Delete after confirming; Do not confirm the deletion; Delete a past reminder
Folders: frontend/
Tests: the page, through the user's actions

Delete button and an accessible confirmation (native dialog). Also a touch height of at least 44 px for the "Change" link, which is 38 px now.

Done when:
- [x] The user must confirm before a reminder is deleted

## Answer

Commit `ebab3c0`, scenarios `f6e89e0`. 119 frontend tests and its 3 scenarios pass through the real button and dialog; Escape, focus and 320 to 1440 px seen in real Chrome. Known: with a 100-character title without spaces the dialog scrolls on a 320x568 screen. qateam: PASS.
