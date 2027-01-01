# Contract: Reminders API

JSON, camelCase, same origin as the site (no CORS).

## Rules for every endpoint

- **Session:** cookie, `HttpOnly`, `Secure` (except on localhost), `SameSite=Lax`. 401 when signed out, on everything not marked *public*.
- **CSRF:** the server sets cookie `XSRF-TOKEN`; every POST, PUT and DELETE returns it in header `X-XSRF-TOKEN`. Missing or wrong: 403. The app calls `GET /api/account` at start, which also sets this cookie (also when it answers 401).
- **Error body, for every request that reaches the app** (Tomcat answers a malformed URL or header itself, in HTML; the site treats any reply it cannot read as `server_error`)**:** `{"error": "<code>", "fields": {"<field>": "<field code>"}}`. `fields` is `{}` when no field is at fault. No other text: the site owns the wording.
- **Error codes:** `invalid_input` 400, `signed_out` 401, `wrong_credentials` 401, `forbidden` 403, `not_found` 404, `email_taken` 409, `too_large` 413, `too_many_attempts` 429, `link_not_valid` 400, `server_error` 500. Any other 4xx (405, 406, 415) keeps its status and sends `invalid_input`. No endpoint takes an upload: `multipart/*` is 415.
- **Field codes:** `missing`, `too_long`, `too_short`, `not_valid`, `in_past`.
- All invalid fields are reported at once. Text is stripped of outer spaces before checking (never the password).
- "Characters" means Unicode code points.
- Someone else's reminder and a reminder that does not exist both give 404.
- No POST is safe to retry blindly, except `POST /api/reminders` with a `requestId`: the site disables the button while a request runs.

## Pages

The server answers these paths with the site's `index.html`: `/`, `/sign-in`, `/sign-up`, `/forgot-password`, `/reset-password` (token in the fragment: `#token=...`), `/reminders/new`, `/reminders/{id}`. Any other path outside `/api` that a browser opens as a page (GET, Accept with `text/html`) gets the same `index.html` with status 404, and the app shows "Page not found". An address whose last part has a dot counts as a file, not as a page. Everything else unknown is 404 with the JSON error. The build of `frontend/` is in `frontend/dist`.

## Endpoints

| Method and path | Body | Success | Errors besides 401, 403, 500 |
|---|---|---|---|
| `GET /api/health` *public* | | 200 `{"status":"ok"}` | |
| `GET /api/account` | | 200 `{"email"}` | |
| `POST /api/account` *public* | `{"email","password"}` | 201 `{"email"}`, signed in | 400, 409 `email_taken`, 429 with `Retry-After` (seconds) |
| `DELETE /api/account` | | 204, signed out everywhere | |
| `POST /api/session` *public* | `{"email","password"}` | 200 `{"email"}` | 400, 401 `wrong_credentials`, 429 with `Retry-After` (seconds) |
| `DELETE /api/session` | | 204 | |
| `GET /api/reminders?limit&offset` | | 200 `{"data":[Reminder],"meta":{"total","limit","offset"}}` | 400 |
| `POST /api/reminders` | ReminderInput | 201 Reminder | 400 |
| `GET /api/reminders/{id}` | | 200 Reminder | 404 |
| `PUT /api/reminders/{id}` | ReminderInput, all fields | 200 Reminder | 400, 404 |
| `DELETE /api/reminders/{id}` | | 204 | 404 |
| `GET /api/push-key` | | 200 `{"publicKey"}` (VAPID, base64url) | |
| `PUT /api/phone` | `{"endpoint","keys":{"p256dh","auth"}}` | 204 | 400 |
| `POST /api/password-reset-requests` *public* | `{"email"}` | 202 `{}`, the same for every address, also over the limit, when no mail goes out | 400 only for a malformed address |
| `POST /api/password-resets` *public* | `{"token","password"}` | 204, not signed in | 400 `invalid_input` or `link_not_valid` |

## Types

- **ReminderInput:** `{"title": string, "description": string|null, "date": "YYYY-MM-DD", "time": "HH:mm", "timeZone": IANA name}`.
- **`requestId`** (only `POST /api/reminders`, optional): a UUID the site makes once per opened form. When this user already has a reminder made with it, that reminder gets the sent fields, as a PUT would do, and comes back with 201: no second one. Another user's same `requestId` has no effect. Malformed: 400 with field `requestId` `not_valid`. It is never returned.
  Title 1 to 100 after stripping; spaces only is `missing`. Description up to 1000, empty becomes null. An impossible date is `date: not_valid`. The moment must be later than now, else `date: in_past`; 08:00:00 at 08:00:00 is already past.
- **Reminder:** `{"id": number, "title", "description": string|null, "dueAt": "2027-01-11T02:00:00Z"}`. The site shows `dueAt` in the phone's current time zone and works out "past" itself (`dueAt <= now`).
- **List:** order `dueAt`, then `id`. `limit` 1 to 100, default 100; `offset` 0 to 999999999.
- **Account:** email checked for shape, up to 254 characters, compared without regard to capitals. Sign-up also refuses, as `not_valid`, an address the mail server could not be given. Password at least 8 characters and at most 72 UTF-8 bytes (`too_long`; the bcrypt limit).

## Phone

- One row per browser push subscription, tied to the session that sent it. A second user signing in and allowing on the same phone takes the row over.
- `endpoint` must be `https` on an allowed push host (`fcm.googleapis.com`, `web.push.apple.com`, `*.push.apple.com`, `updates.push.services.mozilla.com`, `*.notify.windows.com`). The list is configuration, so tests can add a local fake. Otherwise `endpoint: not_valid`. The server follows no redirects.
- Error fields are named `endpoint`, `keys.p256dh` and `keys.auth`, each `missing` or `not_valid`; `endpoint` over 2048 characters is `too_long`. A session that ended meanwhile gets the usual signed-out error.
- Ending a session (sign-out, reset, account deletion, expiry) removes its phone.

## Push message

Encrypted JSON `{"title": string, "body": string (absent without a description), "tag": string}`. The service worker always shows a notification with exactly these; a tap brings a tab of the site to the front as it is, one at `/` first, and opens `/` only when there is none. Leave `body` out when there is no description, never `null`; without a title the notification shows a fixed text. A `body` that would make the message too long for a push service is cut at a whole character and ends in `…`. `tag` is unique per reminder and due moment, so a repeated message replaces the first. Sent with `TTL` 4 weeks and urgency `high`.
