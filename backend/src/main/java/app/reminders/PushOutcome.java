package app.reminders;

/** What a push service made of one notification. */
enum PushOutcome {
    /** Taken by the push service. */
    SENT,
    /** The push service no longer knows the phone. */
    GONE,
    /** May work later. */
    LATER,
    /** Would be refused again. */
    REFUSED
}
