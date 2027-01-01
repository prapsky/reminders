package app.reminders.domain.notification;

import java.time.Instant;

public record Delivery(long reminderId, Instant dueAt, String session, String host, int attempts) {}
