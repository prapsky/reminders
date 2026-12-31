# Tasks: Reminders

Based on `PRD.md` (approved 2026-12-31, sign-in revised the same day). Test cases are in `reminders.feature`.

A task is finished when everything under "Done when" is true and its test cases pass.

## Overview

| No. | Task name | Result | Needs first |
|-----|-----------|--------|-------------|
| 1 | `phone-test` | We know notifications work on real phones | – |
| 2 | `project-setup` | An empty site is online and can run tests | `phone-test` |
| 3 | `email-sign-in` | Users can create an account, sign in and sign out | `project-setup` |
| 4 | `list-reminders` | Users see their own reminders | `email-sign-in` |
| 5 | `create-reminder` | Users can create a reminder | `list-reminders` |
| 6 | `change-reminder` | Users can change a reminder | `create-reminder` |
| 7 | `delete-reminder` | Users can delete a reminder | `create-reminder` |
| 8 | `notification-permission` | Users can allow notifications | `create-reminder` |
| 9 | `send-notifications` | Reminders notify when due | `change-reminder`, `delete-reminder`, `notification-permission` |
| 10 | `delete-account` | Users can delete their account | `send-notifications` |
| 11 | `reset-password` | Users can get back in when they forget their password | `send-notifications` |
| 12 | `load-test` | The site can handle 10,000 users | `send-notifications` |
| 13 | `real-phone-check` | Everything works on real phones | `delete-account`, `reset-password` |
| 14 | `one-week-trial` | The site is ready for more users | `load-test`, `real-phone-check` |

## Task details

### 1. `phone-test`

Build a small throwaway page to test the riskiest part first: notifications.

Done when a notification arrives while the site is closed, on a real iPhone (from the Home Screen) and a real Android phone.

If it fails on either phone, stop and update the PRD before continuing.

### 2. `project-setup`

Done when:
- The hosting is chosen and written down.
- The Spring Boot backend is connected to a PostgreSQL database.
- An empty React.js site opens on a phone through a secure (HTTPS) link, and can get a reply from the backend.
- The test cases in `reminders.feature` can be run with one command, even if they do not pass yet.

### 3. `email-sign-in`

PRD: FR-6

Done when:
- A new user can create an account with an email address and a password; later sign-ins use the same account.
- The email and password rules are checked on the server, and the user sees which field is wrong.
- An email address can have only one account.
- After a wrong email or password, the user sees a message that does not say which was wrong, and can try again.
- After repeated failed sign-ins, the user must wait before trying again.
- Passwords are stored only as a secure hash.
- Users can sign out.
- The server rejects requests from visitors who are not signed in.

### 4. `list-reminders`

PRD: FR-4. Use sample reminders in the database until `create-reminder` is finished.

Done when:
- The list shows title, date and time, with the earliest first.
- Past reminders stay in the list and are marked as past.
- An empty list shows a short message and a way to create a reminder.
- Times are shown in the phone's current time zone.
- Users cannot see another user's reminders.

### 5. `create-reminder`

PRD: FR-1 and section 4 (Fields)

Done when:
- A valid reminder is saved, appears in the list, and is still there after the site is reopened.
- All field rules are checked on the server, and the user sees which field is wrong.
- If saving fails, the user sees an error and keeps what they typed.

### 6. `change-reminder`

PRD: FR-2

Done when:
- The form opens with the current values, and changes are saved.
- The same field rules as `create-reminder` apply.
- Cancelling changes nothing.
- Users cannot change another user's reminder.

The notification part of FR-2 is in `send-notifications`.

### 7. `delete-reminder`

PRD: FR-3

Done when:
- The user must confirm before a reminder is permanently deleted.
- Users cannot delete another user's reminder.

The notification part of FR-3 is in `send-notifications`.

### 8. `notification-permission`

PRD: FR-5

Done when:
- The site asks for permission, and the server remembers which phones to notify.
- If permission is refused or not supported, reminders can still be saved and the user sees a warning.
- On iPhone, the site explains how to add it to the Home Screen.

### 9. `send-notifications`

PRD: FR-5, and the notification parts of FR-2, FR-3 and FR-6

Done when:
- Each due reminder is sent within 1 minute, once to each allowed phone.
- The notification shows the title, and the description if there is one.
- A changed reminder notifies only at its new time.
- A deleted reminder never notifies.
- After sign-out, that phone gets no more of the user's notifications.
- A reminder keeps the same moment when the user changes time zone.

### 10. `delete-account`

PRD: FR-6

Done when:
- The account and all its reminders are permanently deleted.
- No more notifications are sent for that account.

### 11. `reset-password`

PRD: FR-6

Done when:
- The email-sending service is chosen and written down.
- A user can ask for a reset link by email and set a new password with it.
- The site shows the same message whether or not the email address has an account.
- The link works once, for 1 hour.
- After the reset, the old password no longer works and the user is signed out on every phone.

### 12. `load-test`

PRD: General and section 7

Done when 10,000 reminders due in the same minute are each sent exactly once, within 1 minute.

Use test phones or a fake notification service, not real users.

### 13. `real-phone-check`

PRD: FR-5, FR-6 and General

Done when all test cases tagged `@real-phone` pass in Safari on iPhone and Chrome on Android.

### 14. `one-week-trial`

PRD: section 7

Done when a small group has used the site for one week and the server has not missed or repeated any reminder.

After this task, the site can open to more users and work towards 10,000 registered users.
