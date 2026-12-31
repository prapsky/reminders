# 33: load-test-data

Status: ready-for-agent
Worker: backend
Blocked by: 27
Requirements: G-5
Scenarios: None
Folders: load-test/
Tests: the script against a local database

Makes 10,000 users, sessions, phones and reminders for one minute, and a fake push service that counts.

Done when:
- [ ] A script makes 10,000 test users with reminders for the same minute, and a fake notification service
- [ ] Refuses to run against a database that is not local
