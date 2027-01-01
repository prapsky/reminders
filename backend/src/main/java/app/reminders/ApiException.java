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

    private ApiException(HttpStatus status, String code, Map<String, String> fields) {
        super(code, null, false, false);
        this.status = status;
        this.code = code;
        this.fields = fields;
    }

    static ApiException invalid(Map<String, String> fields) {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_input", fields);
    }

    static ApiException signedOut() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "signed_out", Map.of());
    }

    static ApiException wrongCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "wrong_credentials", Map.of());
    }

    static ApiException tooManyAttempts(long retryAfter) {
        var refusal = new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts", Map.of());
        refusal.retryAfter = retryAfter;
        return refusal;
    }

    static ApiException linkNotValid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "link_not_valid", Map.of());
    }

    /** Also for what belongs to someone else. */
    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "not_found", Map.of());
    }

    static ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "email_taken", Map.of());
    }
}
