# 22: save-phone-backend

Status: resolved
Worker: backend
Blocked by: 11
Requirements: None
Scenarios: None
Folders: backend/
Tests: HTTP API against real PostgreSQL

`GET /api/push-key` and `PUT /api/phone`, tied to the session, with the allowed push hosts.

Done when:
- [x] The server remembers which phones to notify for each user
- [x] An endpoint outside the allowed hosts is refused
- [x] A phone moves to the user who signed in last

## Answer

Commit `f5d1bcb`, log check `f6e89e0`. 338 backend tests, 0 failures, 1 skipped. Phone writes go one at a time under a database lock. Ticket 26 checks the address again when sending and skips expired sessions. qateam: PASS.
