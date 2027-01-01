# 17: create-reminder-page

Status: resolved
Worker: frontend
Blocked by: 15, 16
Requirements: FR-1.1, FR-1.2, FR-1.3, FR-1.4
Scenarios: Create a reminder with all fields; Create a reminder without a description; A required field is empty; The date and time are in the past; Saving fails; The title is only spaces; Text that looks like code is shown as plain text; Reminders are still there after the site is reopened
Folders: frontend/
Tests: the page, through the user's actions

The form with native date and time inputs, errors at the field, typed text kept after a failure. Also the icon in the empty list, which DESIGN.md asks for.

Done when:
- [x] The form shows which field is wrong and keeps the text if saving fails

## Answer

Commit `6da6261`, scenarios `b73a5cd`. 88 frontend tests and its 8 scenarios (10 cases) pass. qateam: PASS.
