# reminders

Backend (Java 25 or newer), from `backend/`. Nothing else to install: the build brings its own PostgreSQL.

- Run: `./mvnw spring-boot:test-run`, then open http://localhost:8080/api/health. The data stays in `backend/.localdb/`; stop the app and delete that folder to start empty.
- Test: `./mvnw test`
- The pages come from `frontend/dist`. Build the site first, then start the backend.

The app without the local database (`./mvnw spring-boot:run`, or the jar) needs a PostgreSQL of yours in `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. It listens on 127.0.0.1 unless `SERVER_ADDRESS` says otherwise.

The PostgreSQL binaries in `pom.xml` cover x86-64 and Apple silicon; another ARM machine needs its own `embedded-postgres-binaries-*` artifact.
