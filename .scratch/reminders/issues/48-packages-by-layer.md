# 48: packages-by-layer

Status: resolved
Worker: backend
Blocked by: 43, 46
Requirements: None
Scenarios: None
Folders: backend/, load-test/ and README.md where they name a moved class
Tests: the existing suite; one new test for the direction of dependencies

Every backend class is in the one package `app.reminders`, so nothing stops a layer from using another. The user asked for clean architecture in the folders too (2027-01-01). This replaces "the package stays one" of ticket 43.

```text
app/reminders/
├── RemindersApplication
├── domain/            # values and rules; plain Java only
│   ├── account/  reminder/  notification/
├── application/       # use cases, and the interfaces they need: repositories, mail, push
│   ├── account/  reminder/  notification/
├── adapter/
│   ├── web/           # account/ reminder/ notification/ security/ error/ and the pages
│   ├── persistence/   # account/ reminder/ notification/ with their queries; table/ for the table names
│   ├── push/  mail/  schedule/
└── config/            # reads settings, wires what Spring cannot find itself
```

Dependencies point inward: `adapter` and `config` → `application` → `domain`. An adapter never uses another adapter. `config` may use all.

- Services take repository interfaces from `application`; the JDBC classes in `adapter/persistence` implement them, for example `UserRepository` and `JdbcUserRepository`.
- `Credentials` calls `MailSettings`: the domain may not know the mail library. Sign-up asks through the application layer, by the mailer's own rule, and still names all invalid fields at once.
- `PushSettings` is used by the web and the push code: both see it through one small interface in `application`, without service methods that only pass a value on.
- `Sender` needs no import from `org.springframework.beans`.
- `CurrentUser` is stored in each session by its full class name. After the move an old session cannot be read. Migration V10 ends all sessions once; nothing is hosted, so only test accounts sign in again.

Done when:
- [x] Only `RemindersApplication` is left directly in `app.reminders`, and every class is in the layer it belongs to
- [x] `domain` imports plain Java only. `application` imports no web, JDBC, HTTP, mail or JSON classes, and from Spring only `@Service`, transactions and `PasswordEncoder`
- [x] A test fails when a layer uses one further out, when an adapter uses another adapter, or when a class lands outside the layers. It needs no new dependency, and was seen failing for each case
- [x] A class or method is public only when another package uses it; tests sit in the package of what they test
- [x] An old session gives a normal signed-out answer after the migration, never a 500
- [x] API, texts, SQL, settings and log lines are the same apart from package names, and no test lost a check
- [x] The whole backend suite, the 75 scenarios, the local start and the load test's own tests pass
