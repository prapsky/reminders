# 05: backend-setup

Status: resolved
Worker: backend
Blocked by: None
Requirements: None
Scenarios: None
Folders: backend/
Tests: GET /api/health

Spring Boot with Maven wrapper, `GET /api/health`, the shared error shape, closed-by-default security, security headers.

Done when:
- [x] An empty Spring Boot backend starts and answers one request
- [x] Every unknown /api path answers 401 when signed out

## Answer

Commit `752d35b`. 21 tests pass. qateam: both lines pass; two gaps about malformed requests accepted (PLAN.md decision 14).
