# 40: use-cases

Status: claimed
Worker: backend
Blocked by: 39
Requirements: None
Scenarios: None
Folders: backend/
Tests: controllers with a fake use case; services with fake repositories; the existing suite

Bring all endpoints to `handler-layer` and `list-endpoint-flow` of tech-harness commit `9a77e2b` (user, 2027-01-01). CONTRACT.md does not change: same paths, status codes, field codes and bodies.

- Every controller calls a use case interface that its service declares, never a repository.
- The list: `ListParam`, a page repository that reads total and page in one snapshot and skips the page query when the page starts past the total, a list service, and a reply built from the service's output.
- Each request type has one `toInput` that does all its checks.
- Services know no HTTP: they throw named errors, and one place maps those to status codes.

First, in a commit of its own: `PhoneLogTest` fails now and then. The test database's own log prints the refused row ("Failing row contains") on another thread, before or after the test looks. The application's log is clean. Start that database with `log_error_verbosity=terse`, for the tests and the local start, and let the test wait for the database's line, so that it proves this every time.

Done when:
- [ ] No controller names a repository, and no service names an HTTP status or a request
- [ ] Each controller is tested with a fake use case: exact input, and not called for invalid input
- [ ] Page and total come from one repository function in one snapshot
- [ ] The API behaves as before: the existing HTTP tests pass without a changed expectation
- [ ] `PhoneLogTest` waits for the database's own log line and no phone secret is in it
