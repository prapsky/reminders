package app.reminders;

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
    private final SignInService attempts;
    private final SignIn signIn;

    SessionController(SignInService attempts, SignIn signIn) {
        this.attempts = attempts;
        this.signIn = signIn;
    }

    @PostMapping("/api/session")
    AccountController.Account create(
            @RequestBody AccountController.Credentials body,
            HttpServletRequest request,
            HttpServletResponse response) {
        var fields = body.invalidFields();
        fields.remove("password", "too_short"); // here it is only a wrong password
        if (!fields.isEmpty()) {
            throw ApiException.invalid(fields);
        }
        // shortcut: the peer address; behind a proxy, set how the visitor's address is read (PLAN.md decision 23)
        var user = attempts.check(body.email(), body.password(), request.getRemoteAddr());
        signIn.signIn(user.id(), request, response);
        return new AccountController.Account(user.email());
    }

    @DeleteMapping("/api/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(HttpServletRequest request) {
        request.getSession().invalidate(); // deletes the row, and so whatever is tied to it
    }
}
