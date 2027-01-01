# reminders

A website for reminders. A Java backend (`backend/`) serves both the API and the built React site (`frontend/`).

The API is described in `docs/CONTRACT.md`, and what was decided and why in `docs/PLAN.md`.

## Architecture

### The parts

```mermaid
flowchart LR
    phone["<b>Phone or browser</b><br/>React site, service worker"]
    backend["<b>Spring Boot backend</b><br/>API, built site, sender"]
    db[("PostgreSQL")]
    pushService["<b>Push service</b><br/>Google, Apple, Mozilla, Microsoft"]
    mail["Mail server"]

    phone -->|"pages and /api"| backend
    backend -->|"SQL"| db
    backend -->|"encrypted notification"| pushService
    pushService -->|"notification"| phone
    backend -->|"password reset mail"| mail
```

### The backend's layers

The backend (`backend/src/main/java/app/reminders/`) follows clean architecture. An arrow means "uses": every one points inward, so the rules in the middle know nothing of the web, the database, push or mail.

```mermaid
flowchart TB
    config["<b>config</b><br/>reads settings, wires the parts"]
    subgraph adapter["adapter"]
        direction LR
        web["<b>web</b><br/>endpoints, security, errors"]
        schedule["<b>schedule</b><br/>starts the sender every second"]
        persistence["<b>persistence</b><br/>JDBC classes, queries"]
        push["<b>push</b><br/>Web Push client"]
        mailer["<b>mail</b><br/>SMTP client"]
    end
    subgraph application["application"]
        direction LR
        useCases["<b>use cases</b><br/>account, reminder, notification"]
        ports["<b>interfaces they need</b><br/>...Repository, PushGateway, MailGateway"]
    end
    domain["<b>domain</b><br/>values and rules, plain Java only"]

    config --> adapter
    web -->|"calls"| useCases
    schedule -->|"calls"| useCases
    useCases --> ports
    persistence -.->|"implements"| ports
    push -.->|"implements"| ports
    mailer -.->|"implements"| ports
    useCases --> domain
    ports --> domain
```

| Layer | Holds | May use |
|---|---|---|
| `domain` | Values and rules, such as `Reminder`, `DueMoment`, `AfterPush` | Plain Java only |
| `application` | Use cases, such as `ReminderService` and `Sender`, and the interfaces they need | `domain`; from Spring only `@Service`, transactions and `PasswordEncoder` |
| `adapter` | What talks to the outside: `web`, `persistence`, `push`, `mail`, `schedule` | `application` and `domain`, never another adapter |
| `config` | Settings from the environment, and what Spring cannot build itself | All layers |

`ArchitectureTest` fails when a class breaks these rules.

### How a due reminder reaches a phone

```mermaid
sequenceDiagram
    participant S as Sender
    participant D as PostgreSQL
    participant P as Push service
    participant W as Phone

    loop every second
        S->>D: queue one delivery per phone for each due reminder
        S->>D: claim deliveries for 30 seconds
        S->>P: send the encrypted notification
        P-->>S: answer
        alt accepted
            S->>D: delete the delivery
            P->>W: deliver the notification, which it shows
        else the phone is gone
            S->>D: remove the phone
        else a passing problem
            S->>D: try again later
        end
    end
```

## Install first

- A JDK, Java 25 or newer (`java -version`).
- Node.js 22.12 or newer, which brings npm (`node -v`). On Node 23, npm warns about an unsupported engine; the build still works.
- Google Chrome, for the scenarios only.

Maven and PostgreSQL need no installing: `./mvnw` fetches Maven, and the build brings its own PostgreSQL. The first run needs the internet to download them and the libraries.

## Start the site

From the repository root, in a macOS or Linux shell:

    npm --prefix frontend ci --ignore-scripts && npm --prefix frontend run build && (cd backend && ./mvnw spring-boot:test-run)

It builds the site, then starts the database and the backend. When the log says `Started RemindersApplication`, open http://localhost:8080. The page asks you to sign in; "Create an account" makes a first account. Press Ctrl+C to stop.

- To see it at phone size in Chrome: open the developer tools and switch on the device toolbar.
- The site answers only on this computer, on port 8080, which must be free.
- The data stays in `backend/.localdb/`. To start empty, stop the site and delete that folder.
- Mail goes nowhere: a catcher inside the local start takes it, for any address. Each mail is a text file in `backend/.localdb/mail/`; `cat backend/.localdb/mail/*` shows them, oldest first.
- A link to reset a password starts with `http://localhost:8080`; set `REMINDERS_SITE_URL` before starting to use another. The mail with the link is in that folder.
- The first start makes the key pair for notifications and keeps it there, in `push-keys.properties`.
- Due reminders are sent as notifications while the site runs, and those that came due while it was stopped are sent at the next start. The push services get the placeholder contact `mailto:reminders@example.com`; for a real iPhone, set `REMINDERS_PUSH_SUBJECT` to a contact of your own before starting.
- After a hard kill (`kill -9`, a crash), the old database is still running. The next start fails with `lock file "postmaster.pid" already exists` and stops it; start once more and it works.

## Tests and scenarios

From `backend/`:

- Tests: `./mvnw test`
- Scenarios: `./mvnw -q test-compile exec:java@features` runs `reminders.feature` in the real app and Chrome, and ends with the counts. Build the site first, from the repository root: `npm --prefix frontend ci --ignore-scripts && npm --prefix frontend run build`. It exits with an error while any scenario fails or has steps not written yet. `@real-phone` and `@load` are left out and listed.
  - Some of them: `-Dtags="@FR-1 and not @edge"`, or `-Dscenario="Cancel a change"` (a regular expression on the name). `-Dsteps` prints every step.
  - A check of the runner itself: `-Dfeatures=src/test/resources/runner-check/runner.feature`

The frontend's own tests and lint are in `frontend/README.md`.

## With your own PostgreSQL

`./mvnw spring-boot:run` in `backend/`, or the jar, needs `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`, and a key pair for notifications in `REMINDERS_PUSH_PUBLIC_KEY` and `REMINDERS_PUSH_PRIVATE_KEY`: a VAPID pair, P-256, as base64url (`npx web-push generate-vapid-keys` prints one). Keep it: with another pair, subscribed phones are no longer reached. `REMINDERS_PUSH_SUBJECT` is who a push service may write to about this server: `mailto:name@domain` or an `https:` address. Apple refuses a made-up one. `REMINDERS_PUSH_ALLOWED_HOSTS` replaces the list of push services in `application.properties`. Mail needs `REMINDERS_MAIL_HOST`, `REMINDERS_MAIL_PORT` and `REMINDERS_MAIL_FROM` (one plain address), and, where the provider asks for them, `REMINDERS_MAIL_USERNAME` and `REMINDERS_MAIL_PASSWORD`. `REMINDERS_MAIL_ENCRYPTION` is `starttls` (the default, port 587 with most providers), `tls` (port 465) or `none`, which takes a password only for a server on this computer. `REMINDERS_SITE_URL` is the address people open the site at, such as `https://reminders.example.com`: the link in a reset mail starts with it. It is `https`, or `http` for localhost only, without a path. It listens on 127.0.0.1 unless `SERVER_ADDRESS` says otherwise.

The PostgreSQL binaries in `backend/pom.xml` cover x86-64 and Apple silicon; another ARM machine needs its own `embedded-postgres-binaries-*` artifact.
