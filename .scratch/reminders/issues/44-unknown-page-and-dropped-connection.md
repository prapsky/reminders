# 44: unknown-page-and-dropped-connection

Status: resolved
Worker: backend
Blocked by: 43
Requirements: None
Scenarios: None
Folders: backend/
Tests: the running server, as in `ApiTest` and the test of `PagesController`

From the check of tickets 42 and 43.

- The app has a "Page not found" page that nobody can reach: the server answers an unknown address with JSON. See "Pages" in CONTRACT.md.
- `UnexpectedErrorFilter` (ticket 43) also catches what happens when a phone drops the connection. That is no server error. It also takes the exception away from the container, which cut off a response that had already begun.

Done when:
- [x] A browser opening an unknown address outside `/api` gets `index.html` with status 404 and the usual security headers
- [x] Unknown `/api` paths, missing files such as `/assets/x.js`, other methods and every other error keep their JSON reply, whatever the Accept header says
- [x] A dropped connection is not logged as an error
- [x] A failure after the response has begun is logged once, and the client does not see a complete response
- [x] The whole backend suite passes
