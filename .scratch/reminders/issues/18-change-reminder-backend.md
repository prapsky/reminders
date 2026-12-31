# 18: change-reminder-backend

Status: ready-for-agent
Worker: backend
Blocked by: 16
Requirements: FR-2.2
Scenarios: Change one field; The new value is not valid
Folders: backend/
Tests: HTTP API against real PostgreSQL

`GET` and `PUT /api/reminders/{id}`, own reminders only, same rules as create.

Done when:
- [ ] The server saves valid changes, only to the user's own reminders
