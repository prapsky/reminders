# 10: sign-up-backend

Status: ready-for-agent
Worker: backend
Blocked by: 06, 08
Requirements: FR-6.4, FR-6.10
Scenarios: None
Folders: backend/
Tests: HTTP API against real PostgreSQL

`POST /api/account`, users table, bcrypt, one account per email ignoring capitals (unique index).

Done when:
- [ ] The server checks the rules, stores the password as a secure hash, and allows one account per email
- [ ] Two sign-ups at the same moment give one account
- [ ] The password is in no log and no response
