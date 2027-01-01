# 32: reset-password-page

Status: ready-for-agent
Worker: frontend
Blocked by: 13 (31 for the check)
Requirements: FR-6.7
Scenarios: Reset a forgotten password; Ask for a reset link with an email that has no account
Folders: frontend/
Tests: the page, through the user's actions

Ask for a link; set a new password; a dead link offers a new one. The token is in the URL fragment.

Done when:
- [ ] A user can ask for a link and set a new password; the message is the same for every email address
