# 30: choose-email-service

Status: resolved
Worker: backend
Blocked by: 06
Requirements: G-3
Scenarios: None
Folders: backend/
Tests: a mail sent through the real SMTP code arrives in the local mailbox

Local instead of a real provider (user, 2027-01-01): plain SMTP to a mail catcher on localhost that accepts any test address and sends nothing out. The local start runs it and shows how to read the mails.

Done when:
- [x] The email service is chosen and written down: a local mail catcher for now
- [x] A test email to two different test addresses arrives locally
- [x] SMTP settings come from the environment, so a real provider needs no code change

## Answer

Commit `d734753`, no address in the catcher's log `aeeff5f`. Any provider works through the environment settings; the local start keeps every mail as a file. The site itself sends no mail before ticket 31. qateam: PASS.
