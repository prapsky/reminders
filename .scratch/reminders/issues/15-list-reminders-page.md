# 15: list-reminders-page

Status: resolved
Worker: frontend
Blocked by: 13, 14
Requirements: FR-4.2, FR-4.3, F-6
Scenarios: The earliest reminder comes first; Another user's reminders are not in the list; There are no reminders; A due reminder stays in the list, marked as past; Create an account; A returning user sees their reminders
Folders: frontend/
Tests: the page, through the user's actions

The list in the phone's time zone, past mark (not by colour alone), empty message with a create button, Show more after 100, loading and error states.

Done when:
- [x] The page shows the list in the phone's time zone, marks past reminders, and has a message for an empty list

## Answer

Commit `4637411`, scenarios `0229bd3`. 63 frontend tests and its 6 scenarios pass. qateam: PASS. The icon that DESIGN.md asks for in the empty list is added in ticket 17.
