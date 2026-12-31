# reminders

A website for reminders. A Java backend (`backend/`) serves both the API and the built React site (`frontend/`).

## Install first

- A JDK, Java 25 or newer (`java -version`).
- Node.js 22.12 or newer, which brings npm (`node -v`). On Node 23, npm warns about an unsupported engine; the build still works.
- Google Chrome, for the scenarios only.

Maven and PostgreSQL need no installing: `./mvnw` fetches Maven, and the build brings its own PostgreSQL. The first run needs the internet to download them and the libraries.

## Start the site

From the repository root, in a macOS or Linux shell:

    npm --prefix frontend ci --ignore-scripts && npm --prefix frontend run build && (cd backend && ./mvnw spring-boot:test-run -Dspring-boot.run.main-class=app.reminders.LocalApp)

It builds the site, then starts the database and the backend. When the log says `Started RemindersApplication`, open http://localhost:8080. The page shows `Server status: ok`. Press Ctrl+C to stop.

- To see it at phone size in Chrome: open the developer tools and switch on the device toolbar.
- The site answers only on this computer, on port 8080, which must be free.
- The data stays in `backend/.localdb/`. To start empty, stop the site and delete that folder.
- After a hard kill (`kill -9`, a crash), the old database is still running. The next start fails with `lock file "postmaster.pid" already exists` and stops it; start once more and it works.

## Tests and scenarios

From `backend/`:

- Tests: `./mvnw test`
- Scenarios: `./mvnw -q test-compile exec:java@features` runs `reminders.feature` in the real app and Chrome, and ends with the counts. Build the site first, from the repository root: `npm --prefix frontend ci --ignore-scripts && npm --prefix frontend run build`. It exits with an error while any scenario fails or has steps not written yet. `@real-phone` and `@load` are left out and listed.
  - Some of them: `-Dtags="@FR-1 and not @edge"`, or `-Dscenario="Cancel a change"` (a regular expression on the name). `-Dsteps` prints every step.
  - A check of the runner itself: `-Dfeatures=src/test/resources/runner-check/runner.feature`

The frontend's own tests and lint are in `frontend/README.md`.

## With your own PostgreSQL

`./mvnw spring-boot:run` in `backend/`, or the jar, needs `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. It listens on 127.0.0.1 unless `SERVER_ADDRESS` says otherwise.

The PostgreSQL binaries in `backend/pom.xml` cover x86-64 and Apple silicon; another ARM machine needs its own `embedded-postgres-binaries-*` artifact.
