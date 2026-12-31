# 11: sign-in-backend

Status: claimed
Worker: backend
Blocked by: 10
Requirements: FR-6.1, FR-6.6
Scenarios: Too many failed sign-ins
Folders: backend/
Tests: HTTP API against real PostgreSQL

`GET /api/account`, `POST` and `DELETE /api/session`; sessions and failed attempts in PostgreSQL; limits from PLAN.md decision 9; new session id at sign-in.

Done when:
- [ ] The server handles sign-in and sign-out, makes the user wait after repeated failures, and rejects visitors who are not signed in
- [ ] An unknown email takes the same path and gives the same answer as a wrong password
- [ ] `./mvnw spring-boot:test-run` finds its main class by itself, and README.md uses that short form
