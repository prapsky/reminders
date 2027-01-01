package app.reminders;

import java.util.Map;

record Query(String sql, Map<String, Object> params) {}
