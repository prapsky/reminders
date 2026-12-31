# PRD: Reminders

- **Status:** Approved (2026-12-31); sign-in revised the same day
- **Date:** 2026-12-31
- **Platform:** Mobile site, opened in the phone's browser; not an App Store or Android store app (decided 2026-12-31)
- **Notifications:** Browser notification, also called web push (decided 2026-12-31)
- **First target:** 10,000 users (decided 2026-12-31)
- **Sign-in:** Email and password only (decided 2026-12-31, replaces Google sign-in)
- **Technology:** Java with Spring Boot for the backend, React.js for the frontend, PostgreSQL for the database (decided 2026-12-31)

## 1. Problem

People forget things they planned to do. They need one place to write down what to do and when, and to be reminded at that time.

## 2. Goal

A user can create, change and delete reminders, and is notified when each one is due.

## 3. User stories

| ID | Story |
|----|-------|
| US-1 | As a user, I can create a reminder with a title, description, date and time. |
| US-2 | As a user, I can change a reminder I created. |
| US-3 | As a user, I can delete a reminder I created. |
| US-4 | As a user, I can see my reminders, so I can pick one to change or delete. |
| US-5 | As a user, I get a browser notification when a reminder is due. |
| US-6 | As a user, I have my own account, so my reminders stay private. |

## 4. Fields

| Field | Required | Rules |
|-------|----------|-------|
| Title | Yes | 1–100 characters; spaces alone are not valid |
| Description | No | Up to 1,000 characters |
| Date | Yes | A valid calendar date |
| Time | Yes | Hour and minute, in the user's time zone |

The date and time together must be in the future when the reminder is saved.

If the user moves to another time zone, a saved reminder still notifies at the same moment. The site shows its date and time in the phone's current time zone. For example, a reminder set for 09:00 in Jakarta notifies at 11:00 in Tokyo, and is shown as 11:00 there. (decided 2026-12-31)

## 5. Requirements and acceptance criteria

### FR-1 Create (US-1)

- Given valid input, when the user saves, then the reminder is stored and appears in the list.
- Given an empty title, date or time, when the user saves, then nothing is stored and the missing field is pointed out.
- Given a date and time in the past, when the user saves, then nothing is stored and the user is told to choose a future time.
- When saving fails, the user sees an error and keeps what they typed.

### FR-2 Change (US-2)

- The user can change the title, description, date and time. The form opens with the current values.
- The same validation as Create applies.
- Given a new date or time, then the notification comes at the new time only, not the old one.
- Given the user cancels, then the reminder stays as it was.
- Given a reminder that is already due, when the user sets a future time, then it notifies again at that time.

### FR-3 Delete (US-3)

- The user is asked to confirm before a reminder is deleted.
- Given the user confirms, then the reminder leaves the list and never notifies.
- Deletion is permanent; there is no undo.

### FR-4 List (US-4)

- Shows each reminder's title, date and time, ordered by date and time, earliest first.
- Reminders that are already due stay in the list, marked as past, until the user deletes them.
- When there are no reminders, the user sees a short message and a way to create one.

### FR-5 Notify (US-5)

- Each reminder notifies once on each phone where the user is signed in and allowed notifications. The notification is sent within 1 minute of its date and time.
- The notification shows the title and the description, if there is one.
- It is a browser notification on the phone (web push), and it can arrive when the site is closed.
- If the phone is offline at the due time, the notification arrives after it is back online.
- On iPhone, this only works after the user adds the site to the Home Screen (iOS 16.4 or later). The site explains how to do this.
- The site asks for permission to send notifications. If the user refuses, or the browser does not support them, reminders can still be saved, and the site warns that they will not notify.

### FR-6 Account (US-6)

- A user must sign in with their email and password before they can use reminders.
- A new user creates an account with an email address and a password, and is then signed in.
- Given an email address that is not valid, or a password shorter than 8 characters, then no account is created and the user sees which field is wrong.
- Given an email address that already has an account, then no second account is created and the user is told to sign in instead. Capital letters in the email address make no difference.
- Given a wrong email or password, then the user stays signed out and can try again. The message does not say which of the two was wrong.
- After repeated failed sign-ins, the server makes the user wait before trying again.
- A user who forgot their password can ask for a reset link by email. The site shows the same message whether or not the email address has an account.
- The reset link works once, for 1 hour. The same password rule applies to the new password.
- After the password is reset, the old password no longer works and the user is signed out on every phone.
- Passwords are stored only as a secure hash. They are never stored as readable text, shown or logged.
- Sign-in also works when the site is opened from the iPhone Home Screen.
- Each user can only see, change and delete their own reminders. The server checks this on every request.
- After signing out, that phone no longer receives the user's notifications.
- A user can delete their account, which also permanently deletes their reminders.

### General

- Reminders are still there after the site is closed and reopened.
- The site is designed for phone screens and works in current Safari on iPhone and Chrome on Android.
- An email-sending service is needed to send password reset links.
- A server is needed to send notifications at the due time, because a closed site cannot reliably do it by itself.
- The service supports 10,000 registered users.
- Many people choose the same time, such as 09:00. The 1-minute sending rule still holds when 10,000 reminders are due in the same minute.

## 6. Out of scope for the first version

Repeating reminders, snooze, marking as done, categories, search, sharing, attachments, calendar sync and other ways to sign in, such as Google.

## 7. Success measures

- All acceptance criteria above pass.
- The service reaches 10,000 registered users.
- A load test with 10,000 reminders due in the same minute sends each one once, within 1 minute.
- No reminder is missed or sent twice by the server during one week of real use.

## 8. Open questions

None.
