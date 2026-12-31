# 20: delete-reminder-backend

Status: resolved
Worker: backend
Blocked by: 16, 18
Requirements: FR-3.3, FR-6.12
Scenarios: Delete one of two reminders with the same title and time; A signed-out visitor cannot use reminders; A user cannot reach another user's reminder
Folders: backend/
Tests: HTTP API against real PostgreSQL

`DELETE /api/reminders/{id}`, permanent, own reminders only.

Done when:
- [x] The server permanently deletes only the user's own reminders

## Answer

Commit `1c27200`. 228 backend tests and its 3 scenarios (8 cases) pass. qateam: PASS.
