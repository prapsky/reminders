# 06: database-setup

Status: claimed
Worker: backend
Blocked by: 05
Requirements: None
Scenarios: None
Folders: backend/
Tests: application start against real PostgreSQL

PostgreSQL through JdbcClient, Flyway migrations, settings from the environment, a documented local start.

Done when:
- [ ] The backend is connected to PostgreSQL
- [ ] Tests start their own real PostgreSQL
- [ ] Spring Boot serves the built site from frontend/dist on the page paths in the contract, and still builds when that folder is missing
- [ ] The app listens only on 127.0.0.1 by default
