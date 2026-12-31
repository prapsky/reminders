# 14: list-reminders-backend

Status: ready-for-agent
Worker: backend
Blocked by: 11
Requirements: FR-4.1
Scenarios: The earliest reminder comes first; Another user's reminders are not in the list
Folders: backend/
Tests: HTTP API against real PostgreSQL

Reminders table and `GET /api/reminders`, with paging and an index.

Done when:
- [ ] The server returns only the user's own reminders, earliest first
