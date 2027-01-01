# 43: clean-architecture

Status: resolved
Worker: backend
Blocked by: 41
Requirements: None
Scenarios: None
Folders: backend/
Tests: the domain with plain JUnit; the sender and the reset service with small fakes; the existing suite

Bring the backend to `clean-architecture` of tech-harness `c386153`, with the open points of the code review (user, 2027-01-01). Behaviour, API and database stay exactly the same. Only what breaks a rule moves; the package stays one.

- The rule for a due moment (clock change, later than now, year of four digits) is in `ReminderRequest`, next to JSON reading. It becomes one pure domain function.
- What happens after a push reply (wait, longest wait, give up) is decided inside `Sender`. It becomes one pure function, tested at its limits.
- `Sender` names `PushClient` and its `Reply`; `PasswordResetService` names `Mailer`. Both get an interface of the use case, in its own words, with only what it uses. Message encoding for web push stays in the client.
- Which push hosts are allowed belongs to `PushSettings`, not to a request type.
- From the review: one `SessionRepository` for the sessions table; `OldPasswordFilter` asks a use case; the nested ternary in `PushClient`; an unexpected 500 is logged once with method and route pattern, without personal data; fewer factories in `ApiException`.

Done when:
- [x] No use case or domain file imports web, JDBC, HTTP or mail classes. Spring's `PasswordEncoder` and `TransactionTemplate` may stay
- [x] Each rule above is in one place and has a test at its limits that needs no database or network
- [x] Each new interface belongs to the use case and has only the methods it uses; none between classes of the same ring
- [x] A 500 is in the log once, with its route
- [x] No existing test lost a check, and the whole suite passes
