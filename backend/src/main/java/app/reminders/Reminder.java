package app.reminders;

import java.time.Instant;

/** description is null when there is none. */
record Reminder(long id, String title, String description, Instant dueAt) {}
