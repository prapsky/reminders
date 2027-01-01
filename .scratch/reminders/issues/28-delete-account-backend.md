# 28: delete-account-backend

Status: resolved
Worker: backend
Blocked by: 27
Requirements: FR-6.14
Scenarios: None
Folders: backend/
Tests: HTTP API against real PostgreSQL

`DELETE /api/account`: account, reminders, phones, sessions, attempts and reset links are gone.

Done when:
- [x] The account, its reminders and its phones are permanently deleted, and nothing more is sent
- [x] No row of the user is left in any table
