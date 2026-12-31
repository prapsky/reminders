package app.reminders;

/** One page request: whose reminders, and which part of them. */
record ListParam(long userId, Paging paging) {}
