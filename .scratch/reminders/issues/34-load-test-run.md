# 34: load-test-run

Status: ready-for-agent
Worker: qateam
Blocked by: 33
Requirements: G-6, S-3
Scenarios: 10,000 reminders are due in the same minute
Folders: load-test/
Tests: the real app and the fake push service

Run it, keep the numbers.

Done when:
- [ ] All 10,000 are sent exactly once, within 1 minute
