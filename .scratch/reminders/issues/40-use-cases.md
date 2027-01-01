# 40: use-cases

Status: resolved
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

First, in a commit of its own: `PhoneLogTest` fails now and then. In a failing run the only place with the secrets is the test database's own log ("Failing row contains"), which some test processes print and others do not; why is not known. The application's own lines are clean. Start that database with `log_error_verbosity=terse`, for the tests and the local start, so that it never writes the values, and check the setting itself in a test, because its log lines cannot be relied on to appear.

Done when:
- [x] No controller names a repository, and no service names an HTTP status or a request
- [x] Each controller is tested with a fake use case: exact input, and not called for invalid input
- [x] Page and total come from one repository function in one snapshot
- [x] The API behaves as before: the existing HTTP tests pass without a changed expectation
- [x] The test and local databases run with `log_error_verbosity=terse`, a test proves it, and `PhoneLogTest` keeps all its checks

## Answer

Commits `0418b3d` (database log) and `b092694`. 412 backend tests, 0 failures, 1 skipped, and 58 scenario cases pass; the HTTP test files are unchanged. A limit over 100 stays a 400, as the contract says. qateam: PASS.
