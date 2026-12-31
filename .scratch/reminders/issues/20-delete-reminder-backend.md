# 20: delete-reminder-backend

Status: ready-for-agent
Worker: backend
Blocked by: 16, 18
Requirements: FR-3.3, FR-6.12
Scenarios: Delete one of two reminders with the same title and time; A signed-out visitor cannot use reminders; A user cannot reach another user's reminder
Folders: backend/
Tests: HTTP API against real PostgreSQL

`DELETE /api/reminders/{id}`, permanent, own reminders only.

Done when:
- [ ] The server permanently deletes only the user's own reminders
