package app.reminders.adapter.web.account;

import app.reminders.adapter.web.error.ApiException;
import app.reminders.adapter.web.security.SignIn;
import app.reminders.application.account.SignInUseCase;
import app.reminders.domain.account.Credentials;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SessionController {
    record SignInRequest(String email, String password) {
        Credentials toInput() {
            var credentials = new Credentials(email, password);
            var fields = credentials.invalidFields();
            fields.remove("password", "too_short");
            if (!fields.isEmpty()) {
                throw ApiException.invalid(fields);
            }
            return credentials;
        }

        @Override
        public String toString() {
            return "SignInRequest"; // Spring prints request bodies at debug level
        }
    }

    private final SignInUseCase attempts;
    private final SignIn signIn;

    SessionController(SignInUseCase attempts, SignIn signIn) {
        this.attempts = attempts;
        this.signIn = signIn;
    }

    @PostMapping("/api/session")
    AccountController.Account create(
            @RequestBody SignInRequest body, HttpServletRequest request, HttpServletResponse response) {
        // shortcut: the peer address; behind a proxy, set how the visitor's address is read (PLAN.md decision 23)
        var user = attempts.check(body.toInput(), request.getRemoteAddr());
        signIn.signIn(user.id(), user.passwordVersion(), request, response);
        return new AccountController.Account(user.email());
    }

    @DeleteMapping("/api/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(HttpServletRequest request) {
        request.getSession().invalidate();
    }
}
