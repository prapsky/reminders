# 08: test-setup

Status: resolved
Worker: qateam
Blocked by: 06
Requirements: None
Scenarios: None
Folders: backend/src/test/ (features and steps)
Tests: the runner itself

Cucumber-JVM runs /reminders.feature unchanged: real app, settable clock, real PostgreSQL, Playwright for pages. Steps not written yet are reported as undefined.

Done when:
- [x] One command runs `reminders.feature`
- [x] The one command is in README.md
- [x] @real-phone and @load are left out of the normal run and listed

## Answer

Commit `23d8dbe`. Command: `./mvnw -q test-compile exec:java@features` in `backend/`. 75 cases found (outline rows counted), all undefined; a wrong expectation fails the run. The fake push service comes with ticket 26 and the fake mail server with ticket 30.
