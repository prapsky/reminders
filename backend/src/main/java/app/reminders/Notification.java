package app.reminders;

/** What one delivery sends, and to which phone. */
record Notification(String title, String description, PushSubscription phone) {
    @Override
    public String toString() {
        return "Notification"; // title and description are private
    }
}
