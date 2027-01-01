package app.reminders.adapter.persistence;

import java.util.Map;

public record Query(String sql, Map<String, Object> params) {}
