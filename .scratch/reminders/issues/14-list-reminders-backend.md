# 14: list-reminders-backend

Status: resolved
Worker: backend
Blocked by: 11
Requirements: FR-4.1
Scenarios: None
Folders: backend/
Tests: HTTP API against real PostgreSQL

Reminders table and `GET /api/reminders`, with paging and an index.

Done when:
- [x] The server returns only the user's own reminders, earliest first

## Answer

Commit `bcd0321`. 131 backend tests pass. qateam: PASS. Its two scenarios moved to ticket 15 (PLAN.md decision 26).
