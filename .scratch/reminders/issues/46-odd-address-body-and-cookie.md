# 46: odd-address-body-and-cookie

Status: resolved
Worker: backend
Blocked by: 44
Requirements: FR-1, FR-6
Scenarios: None
Folders: backend/
Tests: the API on the running server

Found by trying to break the finished app. Each one was run twice and failed twice.

- Sign-up accepts addresses the mailer refuses, such as `a..b@example.com` or `john,doe@example.com`. The account exists, but a reset mail can never reach it, and the page says it was sent.
- A `multipart/form-data` request without a boundary gives 500 with the container's HTML page and a stack trace in the log, also when signed out. The app has no uploads.
- A session cookie that decodes to a NUL character gives 500 on every path, with a stack trace in the log.

Done when:
- [x] Sign-up refuses with `not_valid` every address the mailer would refuse, by one shared rule. Addresses that worked before still do, and an account that already has such an address can still sign in and delete itself
- [x] A multipart request to any API path gets the JSON error, 415 where nothing earlier refuses it, and nothing in the log as an error
- [x] A session cookie that cannot be a session id counts as no session: 401 `signed_out` on the API, and the pages load
- [x] When a filter fails before the app's own error reply, the client gets the JSON error and no stack trace or message reaches the log
- [x] The whole backend suite passes
