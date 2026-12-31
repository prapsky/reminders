package app.reminders;

/** Where and how to reach one browser. The endpoint is a secret address: whoever has it can send to it. */
record PushSubscription(String endpoint, String p256dh, String auth) {
    @Override
    public String toString() {
        return "PushSubscription";
    }
}
