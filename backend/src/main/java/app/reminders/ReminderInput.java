package app.reminders;

import java.time.Instant;

/** A reminder as it is to be stored: checked, and the local time turned into a moment. */
record ReminderInput(String title, String description, Instant dueAt) {}
