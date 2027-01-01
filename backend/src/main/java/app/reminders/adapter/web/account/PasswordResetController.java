package app.reminders.adapter.web.account;

import app.reminders.adapter.web.error.ApiException;
import app.reminders.application.account.PasswordResetUseCase;
import app.reminders.domain.account.Credentials;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PasswordResetController {
    record LinkRequest(String email) {
        String toInput() {
            var credentials = new Credentials(email, null);
            String problem = credentials.invalidFields().get("email");
            if (problem != null) {
                throw ApiException.invalid(Map.of("email", problem));
            }
            return credentials.email();
        }

        @Override
        public String toString() {
            return "LinkRequest"; // Spring prints request bodies at debug level
        }
    }

    record ResetRequest(String token, String password) {
        ResetRequest toInput() {
            var fields = new LinkedHashMap<String, String>();
            if (token == null || token.isBlank()) {
                fields.put("token", "missing");
            }
            String problem = new Credentials(null, password).invalidFields().get("password");
            if (problem != null) {
                fields.put("password", problem);
            }
            if (!fields.isEmpty()) {
                throw ApiException.invalid(fields);
            }
            return this;
        }

        @Override
        public String toString() {
            return "ResetRequest"; // neither the token nor the password may reach a log
        }
    }

    private final PasswordResetUseCase resets;

    PasswordResetController(PasswordResetUseCase resets) {
        this.resets = resets;
    }

    @PostMapping("/api/password-reset-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> requestLink(@RequestBody LinkRequest body, HttpServletRequest request) {
        // shortcut: the peer address, as for sign-in (PLAN.md decision 23)
        resets.requestLink(body.toInput(), request.getRemoteAddr());
        return Map.of();
    }

    @PostMapping("/api/password-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@RequestBody ResetRequest body) {
        var input = body.toInput();
        resets.reset(input.token(), input.password());
    }
}
