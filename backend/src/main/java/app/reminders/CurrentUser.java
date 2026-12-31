package app.reminders;

import java.io.Serializable;

/** What the session knows about the signed-in user. */
record CurrentUser(long id) implements Serializable {}
