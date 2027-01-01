package app.reminders.application.reminder;

public record Paging(int limit, int offset) {
    public static final int MAX_LIMIT = 100;

    static Paging of(Integer limit, Integer offset) {
        return new Paging(limit == null ? MAX_LIMIT : limit, offset == null ? 0 : offset);
    }
}
