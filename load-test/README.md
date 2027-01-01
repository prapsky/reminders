# Load test: 10,000 reminders due in the same minute

From the repository root, on macOS or Linux, with the JDK of the main README:

    sh load-test/run.sh

It builds the last commit in `load-test/target/` (uncommitted changes are not tested), starts a new database of its own,
the application's jar and a fake push service, and makes 10,000 users, each with a session, a phone and one reminder,
all due at the same second about 20 s later. The application then sends them by its own schedule and clock. It takes a
few minutes, ends with `PASS` or `FAIL` (exit code 0 or 1), and stops what it started. Nothing else needs stopping; a
site on port 8080 is not disturbed.

- `sh load-test/run.sh 500` runs with 500.
- `sh load-test/run.sh test` runs the load test's own tests.
- `LOAD_TEST_REPLY_MS` is how long the fake push service takes to answer (200).
- `LOAD_TEST_DATABASE_URL`, `_USERNAME`, `_PASSWORD` use another database, which must be on this computer, written as
  `jdbc:postgresql://localhost:PORT/NAME`, and hold no users but the load test's own. Its earlier rows are replaced;
  the application brings the tables up to date. A forwarded port looks local: do not point it at one.

`load-test/target/` grows with each commit tested and may be deleted.

## The result

| Line | Meaning |
|---|---|
| messages arrived | Every message the fake received, copies included |
| phones reached / missed | Phones with at least one message / with none |
| phones reached twice+ | Phones with more than one |
| first / last after due | From the due moment to a message's arrival at the fake |
| still to send at stop | Reminders and notifications left in the database; it stops waiting 180 s after due |
| load | The computer's 1-minute load average; compare it with the number of processor cores |

`PASS`: every phone exactly once, none before the due moment, the last within 60 s, nothing left to send.

## What it does not prove

- The application, the database, the fake and the making of phones share one laptop. Numbers change with what else runs.
- The push service is a fake on this computer: no internet delay, no rate limits, no refusals, and HTTP/1.1 rather than
  the HTTP/2 of real services. Arrival at the fake is not a notification shown on a phone.
- All phones are on one push host. The sender has at most 99 sends under way to one host, so this is the slowest case:
  about 99 divided by the reply time per second, at best.
- One reminder and one phone per user, no one using the site meanwhile, and a database with no older data.
