package app.reminders;

import java.time.Instant;

record ReminderInput(String title, String description, Instant dueAt) {}
