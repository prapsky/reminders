# 19: change-reminder-page

Status: resolved
Worker: frontend
Blocked by: 17, 18
Requirements: FR-2.1, FR-2.4
Scenarios: The form opens with the current values; Cancel a change; A past reminder cannot be saved without a new future time
Folders: frontend/
Tests: the page, through the user's actions

The create form, reused, filled with the current values in the phone's time zone. Also space between the empty list and the "Sign out" button, which touch at 320 px.

Done when:
- [x] The form opens with the current values, and cancelling changes nothing

## Answer

Commit `01bbd54`, scenarios `af68b13`. 103 frontend tests and its 3 scenarios pass; ticket 18's 8 cases now go through the form. qateam: PASS.
