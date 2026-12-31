# 31: reset-password-backend

Status: ready-for-agent
Worker: backend
Blocked by: 11, 27, 30
Requirements: FR-6.8, FR-6.9
Scenarios: A reset link that no longer works
Folders: backend/
Tests: HTTP API against real PostgreSQL, fake SMTP server

Both reset endpoints; token stored only as a hash, used once in one atomic step, 1 hour; ends all sessions; limited requests per address; mail sent outside the request so timing tells nothing.

Done when:
- [ ] The link works once, for 1 hour; a reset stops the old password and signs the user out on every phone
- [ ] The link is built from a configured address, never from the request's Host header
