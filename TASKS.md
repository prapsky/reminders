# Tasks: Reminders

Based on `PRD.md` (approved 2026-12-31, sign-in revised the same day). Test cases are in `reminders.feature`.

The work is split into 14 groups with 37 small tasks. Do one small task at a time.

A group is finished when all its small tasks are finished, everything under "Done when" is true, and its test cases pass.

## Groups

| No. | Group name | Result | Needs first |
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

## Small tasks

### 1. `phone-test`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 1.1 | `phone-test-page` | The test page is built (on the `phone-test` branch) | – |
| 1.2 | `phone-test-iphone` | The notification arrives on a real iPhone while the site is closed | `phone-test-page` |
| 1.3 | `phone-test-android` | The notification arrives on a real Android phone while the site is closed | `phone-test-page` |

Build a small throwaway page to test the riskiest part first: notifications.

Done when a notification arrives while the site is closed, on a real iPhone (from the Home Screen) and a real Android phone.

If it fails on either phone, stop and update the PRD before continuing.

### 2. `project-setup`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 2.1 | `choose-hosting` | The hosting is chosen and written down | `phone-test-iphone`, `phone-test-android` |
| 2.2 | `backend-setup` | An empty Spring Boot backend starts and answers one request | `phone-test-iphone`, `phone-test-android` |
| 2.3 | `database-setup` | The backend is connected to PostgreSQL | `backend-setup` |
| 2.4 | `frontend-setup` | An empty React.js page shows a reply from the backend | `backend-setup` |
| 2.5 | `test-setup` | One command runs `reminders.feature` | `database-setup` |
| 2.6 | `first-deploy` | The empty site opens on a phone through an HTTPS link | `choose-hosting`, `database-setup`, `frontend-setup` |

Done when:
- The hosting is chosen and written down.
- The Spring Boot backend is connected to a PostgreSQL database.
- An empty React.js site opens on a phone through a secure (HTTPS) link, and can get a reply from the backend.
- The test cases in `reminders.feature` can be run with one command, even if they do not pass yet.

### 3. `email-sign-in`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 3.1 | `sign-up-backend` | The server checks the rules, stores the password as a secure hash, and allows one account per email | `database-setup`, `test-setup` |
| 3.2 | `sign-in-backend` | The server handles sign-in and sign-out, makes the user wait after repeated failures, and rejects visitors who are not signed in | `sign-up-backend` |
| 3.3 | `sign-up-page` | A new user can create an account and sees which field is wrong | `frontend-setup`, `sign-up-backend` |
| 3.4 | `sign-in-page` | A user can sign in and sign out, and sees a clear message after a mistake | `frontend-setup`, `sign-in-backend` |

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

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 4.1 | `list-reminders-backend` | The server returns only the user's own reminders, earliest first | `sign-in-backend` |
| 4.2 | `list-reminders-page` | The page shows the list in the phone's time zone, marks past reminders, and has a message for an empty list | `sign-in-page`, `list-reminders-backend` |

PRD: FR-4. Use sample reminders in the database until `create-reminder` is finished.

Done when:
- The list shows title, date and time, with the earliest first.
- Past reminders stay in the list and are marked as past.
- An empty list shows a short message and a way to create a reminder.
- Times are shown in the phone's current time zone.
- Users cannot see another user's reminders.

### 5. `create-reminder`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 5.1 | `create-reminder-backend` | The server checks all field rules and saves the reminder | `list-reminders-backend` |
| 5.2 | `create-reminder-page` | The form shows which field is wrong and keeps the text if saving fails | `list-reminders-page`, `create-reminder-backend` |

PRD: FR-1 and section 4 (Fields)

Done when:
- A valid reminder is saved, appears in the list, and is still there after the site is reopened.
- All field rules are checked on the server, and the user sees which field is wrong.
- If saving fails, the user sees an error and keeps what they typed.

### 6. `change-reminder`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 6.1 | `change-reminder-backend` | The server saves valid changes, only to the user's own reminders | `create-reminder-backend` |
| 6.2 | `change-reminder-page` | The form opens with the current values, and cancelling changes nothing | `create-reminder-page`, `change-reminder-backend` |

PRD: FR-2

Done when:
- The form opens with the current values, and changes are saved.
- The same field rules as `create-reminder` apply.
- Cancelling changes nothing.
- Users cannot change another user's reminder.

The notification part of FR-2 is in `send-notifications`.

### 7. `delete-reminder`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 7.1 | `delete-reminder-backend` | The server permanently deletes only the user's own reminders | `create-reminder-backend` |
| 7.2 | `delete-reminder-page` | The user must confirm before a reminder is deleted | `list-reminders-page`, `delete-reminder-backend` |

PRD: FR-3

Done when:
- The user must confirm before a reminder is permanently deleted.
- Users cannot delete another user's reminder.

The notification part of FR-3 is in `send-notifications`.

### 8. `notification-permission`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 8.1 | `save-phone-backend` | The server remembers which phones to notify for each user | `sign-in-backend` |
| 8.2 | `allow-notifications-page` | The site asks for permission, and warns the user if it is refused or not supported | `create-reminder-page`, `save-phone-backend` |
| 8.3 | `iphone-home-screen-guide` | The site explains how to add it to the iPhone Home Screen | `allow-notifications-page` |

PRD: FR-5

Done when:
- The site asks for permission, and the server remembers which phones to notify.
- If permission is refused or not supported, reminders can still be saved and the user sees a warning.
- On iPhone, the site explains how to add it to the Home Screen.

### 9. `send-notifications`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 9.1 | `show-notification` | The phone shows the title, and the description if there is one | `allow-notifications-page` |
| 9.2 | `send-due-reminders` | The server sends each due reminder within 1 minute, once to each allowed phone, also after a time zone change | `create-reminder-backend`, `show-notification` |
| 9.3 | `stop-old-notifications` | No notification comes for an old time, a deleted reminder or a signed-out phone | `send-due-reminders`, `change-reminder-backend`, `delete-reminder-backend` |

PRD: FR-5, and the notification parts of FR-2, FR-3 and FR-6

Done when:
- Each due reminder is sent within 1 minute, once to each allowed phone.
- The notification shows the title, and the description if there is one.
- A changed reminder notifies only at its new time.
- A deleted reminder never notifies.
- After sign-out, that phone gets no more of the user's notifications.
- A reminder keeps the same moment when the user changes time zone.

### 10. `delete-account`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 10.1 | `delete-account-backend` | The account, its reminders and its phones are permanently deleted, and nothing more is sent | `stop-old-notifications` |
| 10.2 | `delete-account-page` | A user can delete their account on the site | `sign-in-page`, `delete-account-backend` |

PRD: FR-6

Done when:
- The account and all its reminders are permanently deleted.
- No more notifications are sent for that account.

### 11. `reset-password`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 11.1 | `choose-email-service` | The email service is chosen, and a test email arrives | `backend-setup` |
| 11.2 | `reset-password-backend` | The link works once, for 1 hour; a reset stops the old password and signs the user out on every phone | `sign-in-backend`, `stop-old-notifications`, `choose-email-service` |
| 11.3 | `reset-password-page` | A user can ask for a link and set a new password; the message is the same for every email address | `sign-in-page`, `reset-password-backend` |

PRD: FR-6

Done when:
- The email-sending service is chosen and written down.
- A user can ask for a reset link by email and set a new password with it.
- The site shows the same message whether or not the email address has an account.
- The link works once, for 1 hour.
- After the reset, the old password no longer works and the user is signed out on every phone.

### 12. `load-test`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 12.1 | `load-test-data` | A script makes 10,000 test users with reminders for the same minute, and a fake notification service | `stop-old-notifications` |
| 12.2 | `load-test-run` | All 10,000 are sent exactly once, within 1 minute | `load-test-data` |

PRD: General and section 7

Done when 10,000 reminders due in the same minute are each sent exactly once, within 1 minute.

Use test phones or a fake notification service, not real users.

### 13. `real-phone-check`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 13.1 | `iphone-check` | All `@real-phone` test cases for iPhone pass in Safari and from the Home Screen | every task in groups 3–11 |
| 13.2 | `android-check` | All `@real-phone` test cases for Android pass in Chrome | every task in groups 3–11 |

PRD: FR-5, FR-6 and General

Done when all test cases tagged `@real-phone` pass in Safari on iPhone and Chrome on Android.

### 14. `one-week-trial`

| No. | Small task | Finished when | Needs first |
|-----|------------|---------------|-------------|
| 14.1 | `one-week-trial` | No reminder is missed or repeated in one week with a small group | `load-test-run`, `iphone-check`, `android-check` |

PRD: section 7

Done when a small group has used the site for one week and the server has not missed or repeated any reminder.

After this task, the site can open to more users and work towards 10,000 registered users.
