# reminders

Backend (Java 25 or newer), from `backend/`. Nothing else to install: the build brings its own PostgreSQL.

- Run: `./mvnw spring-boot:test-run`, then open http://localhost:8080/api/health. The data stays in `backend/.localdb/`; stop the app and delete that folder to start empty.
- Test: `./mvnw test`
- Scenarios: `./mvnw -q test-compile exec:java@features` runs `reminders.feature` in the real app and the installed Google Chrome, and ends with the counts. Build the site first. It exits with an error while any scenario fails or has steps not written yet. `@real-phone` and `@load` are left out and listed.
  - Some of them: `-Dtags="@FR-1 and not @edge"`, or `-Dscenario="Cancel a change"` (a regular expression on the name). `-Dsteps` prints every step.
  - A check of the runner itself: `-Dfeatures=src/test/resources/runner-check/runner.feature`
- The pages come from `frontend/dist`. Build the site first, then start the backend.

The app without the local database (`./mvnw spring-boot:run`, or the jar) needs a PostgreSQL of yours in `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. It listens on 127.0.0.1 unless `SERVER_ADDRESS` says otherwise.

The PostgreSQL binaries in `pom.xml` cover x86-64 and Apple silicon; another ARM machine needs its own `embedded-postgres-binaries-*` artifact.
