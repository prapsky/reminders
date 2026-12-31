package app.reminders;

import java.util.Map;

/** One statement and its values. */
record Query(String sql, Map<String, Object> params) {}
