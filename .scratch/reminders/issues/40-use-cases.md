# 40: use-cases

Status: ready-for-agent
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

Done when:
- [ ] No controller names a repository, and no service names an HTTP status or a request
- [ ] Each controller is tested with a fake use case: exact input, and not called for invalid input
- [ ] Page and total come from one repository function in one snapshot
- [ ] The API behaves as before: the existing HTTP tests pass without a changed expectation
