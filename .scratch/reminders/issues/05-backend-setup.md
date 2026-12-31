# 05: backend-setup

Status: claimed
Worker: backend
Blocked by: None
Requirements: None
Scenarios: None
Folders: backend/
Tests: GET /api/health

Spring Boot with Maven wrapper, `GET /api/health`, the shared error shape, closed-by-default security, security headers.

Done when:
- [ ] An empty Spring Boot backend starts and answers one request
- [ ] Every unknown /api path answers 401 when signed out
