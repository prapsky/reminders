# 08: test-setup

Status: ready-for-agent
Worker: qateam
Blocked by: 06
Requirements: None
Scenarios: None
Folders: backend/src/test/ (features and steps)
Tests: the runner itself

Cucumber-JVM runs /reminders.feature unchanged: real app, settable clock, real PostgreSQL, fake push service, Playwright for pages. Steps not written yet are reported as undefined.

Done when:
- [ ] One command runs `reminders.feature`
- [ ] The one command is in README.md
- [ ] @real-phone and @load are left out of the normal run and listed
