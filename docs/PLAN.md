# Decisions

What was decided while building, and why. Code and migrations cite these numbers as "PLAN.md decision N". Missing numbers were about the work itself, not the product. The API is in `docs/CONTRACT.md`. Numbers 01 to 47 after "ticket" are files in `.scratch/reminders/issues/`.

| No. | Decision | Reason |
|---|---|---|
| 1 | The throwaway phone test lives on its own branch `phone-test`, in a worktree next to the repo | `TASKS.md` names that branch; it must not end up in the product PR |
| 2 | One deployable: Spring Boot also serves the built React site | One origin, so no CORS and simple cookies |
| 3 | `backend/` (Maven, Spring Boot, JdbcClient, Flyway) and `frontend/` (Vite, React, TypeScript) | Smallest usual setup for the chosen technology |
| 4 | One BDD runner: Cucumber-JVM starts the real app with a settable clock and a real PostgreSQL; Playwright for Java drives the pages | One command, no test-only endpoints in the product |
| 5 | Tests run on a real PostgreSQL that the test run starts itself | Docker is not running here; H2 would not prove locking |
| 6 | Sending: when due, one row per reminder, moment and phone (unique), then sent with retries. After a crash a message may be sent again with the same `tag`, which replaces the first on the phone | Missing a reminder is worse than a hidden repeat; web push offers no true exactly-once |
| 7 | Push messages are kept for a phone that is offline up to 4 weeks | The longest that push services allow |
| 8 | From `DESIGN.md`: colours, type, pill buttons, input, empty and error rules. Not used: hero, album art, zig-zag sections, Spotify name. Cards get a 16px radius, input borders a lighter grey | Those parts fit a landing page; 9999px corners cut off text in a card; `#4d4d4d` is too faint for an input edge |
| 9 | Failed sign-ins: after 5 for one email from one address, or 50 from one address, wait 15 minutes. Same answer whether or not the account exists | PRD gives no numbers; the address part stops a stranger from locking a user out |
| 10 | Sessions last 400 days after the last visit | If a session ends, its phone stops notifying; reminders can be far ahead |
| 11 | Passwords: bcrypt, 72 bytes at most | bcrypt ignores what comes after |
| 12 | Email goes out over plain SMTP | Works with every provider, so choosing one changes only settings |
| 13 | A time skipped by a clock change moves later; a time that occurs twice means the first | Java's normal behaviour |
| 14 | Malformed requests that Tomcat or the firewall refuses may lack the JSON body or the security headers (ticket 05, two gaps accepted). So a malformed page address, such as one with `//` or `;`, shows a plain error instead of "Page not found" (ticket 47) | The site never sends them and nothing internal leaks |
| 15 | The app listens on 127.0.0.1 unless configured otherwise | Local only for now |
| 21 | Sign-up is limited to 20 tries in 15 minutes from one network address, then it waits 15 minutes; a taken email counts, a malformed request does not (user, 2027-01-02) | The 409 for a known address is what the PRD asks for, so without a limit one address could ask for any number of emails. 20 and not fewer, because phones on one mobile network or Wi-Fi can share an address |
| 22 | A value of the wrong JSON type gives 400 without naming the field; an email needs a dot in its domain | The site never sends the first; the second is the usual shape of a real address |
| 23 | Before hosting behind a proxy: set how the visitor's address is read, because the limits on sign-in, sign-up and reset mails use it | On localhost there is no proxy |
| 25 | The main-class fix is an annotation on `LocalApp`, not a setting in `pom.xml` (ticket 11) | A setting there would also change `spring-boot:run` |
| 27 | The empty list gets one icon as inline SVG, in ticket 17 | DESIGN.md asks for an icon there; one icon needs no icon library |
| 28 | Before hosting: decide on a limit for the number of reminders per user | The PRD asks for none, and the site is local |
| 29 | When the session has ended at the moment of saving, the user goes to sign-in and the typed text is not kept | A session lasts 400 days, so this is rare. Keeping it would leave private text on the phone after sign-out. The user may want to change this |
| 30 | The VAPID key pair is a setting from the environment, and the server does not start without a valid one. The local start makes a pair once and keeps it in a git-ignored place next to the local database; tests make their own | A key in the code would be a leaked secret; a new pair at each start would silently cut off every phone that is already subscribed |
| 31 | A session has at most one phone, and an endpoint belongs to at most one session; the newest `PUT /api/phone` wins on both | A browser has one subscription per site, and a renewed one replaces the old one |
| 32 | The backend keeps hand-written SQL with `JdbcClient`, one builder record per query; no query builder library (user, 2027-01-01) | The queries are short and fixed, with no optional filters. Look at it again if a search with many optional filters comes |
| 34 | The local mail catcher runs inside the local start, on 127.0.0.1 only, and writes each mail to a file under the git-ignored `backend/.localdb/`; it never relays | Nothing to install, and a reset link never leaves the computer |
| 36 | `limit` over 100 is a 400, the default is 100, order by `dueAt` | The site already uses it |
| 37 | The local and test database logs errors with `log_error_verbosity=terse`. Before hosting: set the same on the hosted database | PostgreSQL's own log otherwise repeats the values of a refused row, such as a phone's address and keys |
| 38 | A tap on a notification does not move an open tab to `/` | It would throw away a half-written reminder |
| 39 | A phone that is allowed only after a reminder was handled gets nothing for it, and reminders already past when the sender first comes to a database are not sent | Otherwise a new phone would show old reminders all at once |
| 40 | The VAPID subject is a setting; the local start has a placeholder | Push services want a contact; Apple refuses a placeholder, so a real iPhone test needs a real one from the user |
| 41 | The Home Screen guide also shows on iPad; its steps follow Apple's user guide for iOS 16 to 27 in words that fit all of them | An iPad has the same rule for web push. The names must still be checked on a real iPhone (ticket 35) |
| 42 | A description too long for one push message (4096 bytes) is cut at a whole character and ends in an ellipsis | Push services refuse more; the full text stays in the reminder |
| 43 | A push service's 401 or 403 is tried again like an outage (ticket 27 changes it; ticket 26 drops the message) | It means our key or contact is wrong. Once that is fixed, the reminder should still arrive |
| 45 | When a push service takes the message but needs more than 10 s to answer, the sender sends it again; the same `tag` lets the phone replace the first. Kept | Waiting longer would hold up other messages, and not sending again could lose one. Replacing must still be seen on a real phone (tickets 35, 36) |
| 46 | Reset mails: at most 3 an hour for one account and 20 requests an hour from one network address; over that the answer is still 202 and no mail goes out. A new link does not stop an older one that still counts; a successful reset stops all of that account's links, and clears its failed sign-ins | The PRD gives no numbers. A different answer would tell who has an account, and no limit would let a stranger flood a mailbox |
| 47 | The address in the reset link comes from a setting, with `http://localhost:8080` in the local start | The request's Host header can be forged, and would then send the secret to a stranger |
| 48 | `users.password_version` goes up with each reset, and a session made with an older one ends at its next request (one small query per signed-in request) | A sign-in that overlaps a reset could otherwise leave a working session of the old password |
| 49 | Reset mails wait in memory: 2 sent at a time, 100 waiting, more are dropped; what waits is lost when the server stops | The user can ask again, and the page cannot tell them a mail failed without telling who has an account |
| 50 | A reset mail that failed to send still counts towards the 3 an hour. Kept | A mail server can take a mail and fail afterwards, so the link may have arrived. Look again when a real mail provider is chosen |
| 51 | A create request carries a `requestId` made once per opened form; the same one again updates that reminder (ticket 41, 42) | A lost reply followed by a second tap stored the reminder twice, and the user was notified twice |
| 52 | Changing a reminder without touching its date or time keeps its moment (ticket 42); how it is sent: 58 | PRD section 4: a saved reminder still notifies at the same moment |
| 53 | When the session ends while a form is open, the sign-in page says so. Whether typed text is kept stays the user's choice (decision 29) | The review found that a reset on another phone also causes this, so it is less rare than decision 29 says |
| 54 | Before hosting, added to 21, 23, 28, 37: trust the proxy's HTTPS header so cookies get `Secure`; count IPv6 by /64; cap the sessions per user; measure the 1-minute rule again with two phones per user and slower push replies; unsubscribe the browser at sign-out | Security and spec review; none matters on localhost |
| 57 | A page visit to an unknown address gets the site with status 404 instead of JSON | The check of ticket 42 found that nobody could reach the app's "Page not found" page |
| 58 | An untouched date and time are sent in UTC | In an hour that occurs twice, the zone of the form moved the reminder one hour |
| 59 | The backend is split by layer: `domain`, `application`, `adapter`, `config`, with features inside, repository interfaces in `application`, and a test that guards the direction (user, 2027-01-01; ticket 48) | In one package any class could use any other |
| 60 | The move ends every session once (migration V10) | A session stores the full class name of the signed-in user; nothing is hosted yet, so this is the cheapest moment |
