package app.reminders;

import java.time.Instant;

/** A claimed delivery: which one it is, and how often it has been tried (this time counted). */
record Delivery(long reminderId, Instant dueAt, String session, String host, int attempts) {}
