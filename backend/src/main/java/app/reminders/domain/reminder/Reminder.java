package app.reminders.domain.reminder;

import java.time.Instant;

/** description is null when there is none. */
public record Reminder(long id, String title, String description, Instant dueAt) {}
