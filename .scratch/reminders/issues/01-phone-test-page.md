# 01: phone-test-page

Status: resolved
Worker: frontend
Blocked by: None
Requirements: None
Scenarios: None
Folders: worktree ../reminders-phone-test, branch phone-test
Tests: the page in a local Chrome; the server's send function

Throwaway page to test the riskiest part: web push. One small Node server and one static page: manifest, service worker, an Allow button, and a button that sends a notification after 60 seconds, so there is time to close the site. The page explains Add to Home Screen on iPhone. Keys come from the environment or a git-ignored file. Steps for tickets 02 and 03 go in its README.

Done when:
- [x] The test page is built (on the `phone-test` branch)
- [x] Permission, subscription and delayed sending work in local Chrome
- [x] README gives the exact steps for iPhone and Android
- [x] No key or subscription is committed

## Answer

Commit `571a7eb` on branch `phone-test`. Independent check: PASS. Not run: real phones and offline delivery (tickets 02 and 03).
