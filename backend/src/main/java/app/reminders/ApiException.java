package app.reminders;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** A refusal with a code from the contract. ApiErrorController writes the body. */
class ApiException extends RuntimeException {
    final HttpStatus status;
    final String code;
    final Map<String, String> fields;
    /** Seconds, for the Retry-After header; null = no such header. */
    Long retryAfter;

    ApiException(HttpStatus status, String code) {
        this(status, code, Map.of());
    }

    private ApiException(HttpStatus status, String code, Map<String, String> fields) {
        super(code, null, false, false);
        this.status = status;
        this.code = code;
        this.fields = fields;
    }

    static ApiException invalid(Map<String, String> fields) {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_input", fields);
    }
}
