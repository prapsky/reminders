package app.reminders;

/** Which part of a list. The only place that knows the default and the maximum (CONTRACT.md: "List"). */
record Paging(int limit, int offset) {
    static final int MAX_LIMIT = 100;

    /** null = not sent. */
    static Paging of(Integer limit, Integer offset) {
        return new Paging(limit == null ? MAX_LIMIT : limit, offset == null ? 0 : offset);
    }
}
