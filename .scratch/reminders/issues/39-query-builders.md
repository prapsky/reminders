# 39: query-builders

Status: resolved
Worker: backend
Blocked by: 22, 30
Requirements: None
Scenarios: None
Folders: backend/
Tests: query tests without a database; the repositories on real PostgreSQL; the existing suite

Bring all database code to `repository-layer` of tech-harness commit `9a77e2b` (user, 2027-01-01). Behaviour stays exactly the same.

- `ReminderQueries` and `PhoneQueries` become a names class per table (`ReminderTable`, `PhoneTable`) and one small builder record per query with `build()`. The list and its count share one builder. One shared `Query` record.
- `UserRepository` and `SignInFailureRepository` get the same shape; their SQL is inside the methods now.
- `JdbcClient` and hand-written SQL stay; no new dependency, no migration.

Done when:
- [x] No SQL outside a query builder in `backend/src/main/java`, one builder per query, none touches the database
- [x] Table and column names are defined once per table
- [x] Every builder has a test of its exact SQL and values
- [x] The old `*Queries` classes are gone, and no existing test lost a check

## Answer

Commit `afb07f6`. 17 builders, each with a test of its exact SQL and values; no SQL text changed. qateam: PASS.
