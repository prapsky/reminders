package app.reminders.adapter.web.error;

import java.util.Map;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    final HttpStatus status;
    final String code;
    public final Map<String, String> fields;
    Long retryAfterSeconds;

    ApiException(HttpStatus status, String code) {
        this(status, code, Map.of());
    }

    private ApiException(HttpStatus status, String code, Map<String, String> fields) {
        super(code, null, false, false);
        this.status = status;
        this.code = code;
        this.fields = fields;
    }

    public static ApiException invalid(Map<String, String> fields) {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_input", fields);
    }
}
