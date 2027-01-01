# 45: repeated-hour-and-flaky-tests

Status: resolved
Worker: frontend
Blocked by: 42
Requirements: FR-5
Scenarios: None
Folders: frontend/
Tests: the pages with a fake API, in the existing test files

From the check of ticket 42.

- A reminder due at 01:30 UTC on 2027-10-31, opened in Europe/Berlin (shown as 02:30, an hour that occurs twice) and saved with only a new title, moves to 00:30 UTC. An untouched date and time go to the server as the UTC date and time of `dueAt` with time zone `UTC`, so no clock change can touch them.
- `App.test.tsx` "a visitor who opens /reminders/new lands on /sign-in" and `PasswordReset.test.tsx` "the token leaves the address..." failed now and then under load.

Done when:
- [x] Changing only the title keeps the exact moment, also in the second of two equal hours; a changed date or time still counts in the zone at saving
- [x] The `shortcut:` comment that described this limit is gone
- [x] The cause of each flaky test is known and removed, without weaker checks; the whole frontend suite passes 20 times in a row under load
- [x] Tests, types, lint and build pass
