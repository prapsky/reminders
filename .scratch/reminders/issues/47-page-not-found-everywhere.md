# 47: page-not-found-everywhere

Status: claimed
Worker: frontend
Blocked by: 44
Requirements: None
Scenarios: None
Folders: frontend/
Tests: `App.test.tsx`

From the second check of ticket 42. `App.tsx` sends a visitor from every unknown address to `/sign-in`, and treats everything under `/reminders/` as a reminder, so `/reminders/1/` says that reminder 1 may have been deleted.

Done when:
- [ ] Signed in and signed out, every address that is not a page of CONTRACT.md says "Page not found" and keeps the address, also `/reminders/`, `/reminders/abc`, `/reminders/1/` and `/sign-in/`
- [ ] A visitor who opens a page that needs an account still lands on `/sign-in`
- [ ] A reminder number that does not exist still says the reminder was not found
- [ ] Tests, types, lint and build pass
