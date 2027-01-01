# 06: database-setup

Status: resolved
Worker: backend
Blocked by: 05
Requirements: None
Scenarios: None
Folders: backend/
Tests: application start against real PostgreSQL

PostgreSQL through JdbcClient, Flyway migrations, settings from the environment, a documented local start.

Done when:
- [x] The backend is connected to PostgreSQL
- [x] Tests start their own real PostgreSQL
- [x] Spring Boot serves the built site from frontend/dist on the page paths in the contract, and still builds when that folder is missing
- [x] The app listens only on 127.0.0.1 by default

## Answer

Commit `7f1cc79`, restart test `d61fdfd`. 39 backend tests pass. qateam: PASS.
