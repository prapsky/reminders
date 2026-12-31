# 17: create-reminder-page

Status: ready-for-agent
Worker: frontend
Blocked by: 15, 16
Requirements: FR-1.1, FR-1.2, FR-1.3, FR-1.4
Scenarios: Create a reminder with all fields; Create a reminder without a description; A required field is empty; The date and time are in the past; Saving fails; The title is only spaces; Text that looks like code is shown as plain text; Reminders are still there after the site is reopened
Folders: frontend/
Tests: the page, through the user's actions

The form with native date and time inputs, errors at the field, typed text kept after a failure.

Done when:
- [ ] The form shows which field is wrong and keeps the text if saving fails
