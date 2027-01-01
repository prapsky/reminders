package app.reminders;

import java.time.Instant;

record Delivery(long reminderId, Instant dueAt, String session, String host, int attempts) {}
