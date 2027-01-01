package app.reminders;

record Paging(int limit, int offset) {
    static final int MAX_LIMIT = 100;

    static Paging of(Integer limit, Integer offset) {
        return new Paging(limit == null ? MAX_LIMIT : limit, offset == null ? 0 : offset);
    }
}
