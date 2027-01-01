package app.reminders.domain.reminder;

import java.time.Instant;

public record ReminderInput(String title, String description, Instant dueAt) {}
