# 30: choose-email-service

Status: claimed
Worker: backend
Blocked by: 06
Requirements: G-3
Scenarios: None
Folders: backend/
Tests: a mail sent through the real SMTP code arrives in the local mailbox

Local instead of a real provider (user, 2027-01-01): plain SMTP to a mail catcher on localhost that accepts any test address and sends nothing out. The local start runs it and shows how to read the mails.

Done when:
- [ ] The email service is chosen and written down: a local mail catcher for now
- [ ] A test email to two different test addresses arrives locally
- [ ] SMTP settings come from the environment, so a real provider needs no code change

## Check

qateam: every "Done when" line passes. Open: when the local catcher cannot write a mail, its library logs the recipient's address.
