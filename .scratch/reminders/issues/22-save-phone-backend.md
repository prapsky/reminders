# 22: save-phone-backend

Status: ready-for-agent
Worker: backend
Blocked by: 11
Requirements: None
Scenarios: None
Folders: backend/
Tests: HTTP API against real PostgreSQL

`GET /api/push-key` and `PUT /api/phone`, tied to the session, with the allowed push hosts.

Done when:
- [ ] The server remembers which phones to notify for each user
- [ ] An endpoint outside the allowed hosts is refused
- [ ] A phone moves to the user who signed in last
