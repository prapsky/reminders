package app.reminders.domain.notification;

public record Notification(String title, String description, PushSubscription phone) {
    @Override
    public String toString() {
        return "Notification"; // title and description are private
    }
}
