# 18: change-reminder-backend

Status: resolved
Worker: backend
Blocked by: 16
Requirements: FR-2.2
Scenarios: Change one field; The new value is not valid
Folders: backend/
Tests: HTTP API against real PostgreSQL

`GET` and `PUT /api/reminders/{id}`, own reminders only, same rules as create.

Done when:
- [x] The server saves valid changes, only to the user's own reminders

## Answer

Commit `4bc565f`. 222 backend tests and its 2 scenarios (8 cases) pass. qateam: PASS. Ticket 19 moves these scenarios from requests to the form.
