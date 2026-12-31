# 16: create-reminder-backend

Status: resolved
Worker: backend
Blocked by: 14
Requirements: F-1, F-2, F-3, F-4, F-5, G-1
Scenarios: The date does not exist; Title length limits; Description length limits; The time is close to now; A leap day is a valid date
Folders: backend/
Tests: HTTP API against real PostgreSQL

`POST /api/reminders` with all rules of PRD section 4.

Done when:
- [x] The server checks all field rules and saves the reminder

## Answer

Commit `165b93f`. 191 backend tests and its 5 scenarios (9 cases) pass. qateam: PASS.
