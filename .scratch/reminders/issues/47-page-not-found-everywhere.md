# 47: page-not-found-everywhere

Status: resolved
Worker: frontend
Blocked by: 44
Requirements: None
Scenarios: None
Folders: frontend/
Tests: `App.test.tsx`

From the second check of ticket 42. `App.tsx` sends a visitor from every unknown address to `/sign-in`, and treats everything under `/reminders/` as a reminder, so `/reminders/1/` says that reminder 1 may have been deleted.

Done when:
- [x] Signed in and signed out, every address that is not a page of CONTRACT.md says "Page not found" and keeps the address, also `/reminders/`, `/reminders/abc`, `/reminders/1/` and `/sign-in/`. Not for a malformed address that the firewall refuses, such as `//nowhere` or `/reminders/1;x`: decision 14 in `docs/PLAN.md`
- [x] A visitor who opens a page that needs an account still lands on `/sign-in`
- [x] A reminder number that does not exist still says the reminder was not found
- [x] Tests, types, lint and build pass
