package app.reminders;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.CookieSerializer.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AccountController {
    /** The body as sent. */
    record SignUpRequest(String email, String password) {
        /** @throws ApiException naming every invalid field */
        Credentials toInput() {
            var credentials = new Credentials(email, password);
            var fields = credentials.invalidSignUpFields();
            if (!fields.isEmpty()) {
                throw ApiException.invalid(fields);
            }
            return credentials;
        }

        @Override
        public String toString() {
            return "SignUpRequest"; // Spring prints request bodies at debug level
        }
    }

    record Account(String email) {}

    private final AccountUseCase accounts;
    private final SignIn signIn;
    private final CookieSerializer cookies;

    AccountController(AccountUseCase accounts, SignIn signIn, CookieSerializer cookies) {
        this.accounts = accounts;
        this.signIn = signIn;
        this.cookies = cookies;
    }

    /** The site calls this at every start, so the cookie is renewed here: it lasts 400 days from the last visit. */
    @GetMapping("/api/account")
    Account get(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user,
            HttpServletRequest request,
            HttpServletResponse response) {
        String email = accounts.email(user.id());
        cookies.writeCookieValue(new CookieValue(request, response, request.getSession().getId()));
        return new Account(email);
    }

    @PostMapping("/api/account")
    @ResponseStatus(HttpStatus.CREATED)
    Account create(@RequestBody SignUpRequest body, HttpServletRequest request, HttpServletResponse response) {
        Credentials credentials = body.toInput();
        signIn.signIn(accounts.signUp(credentials), 0, request, response); // a new account has version 0
        return new Account(credentials.email());
    }

    @DeleteMapping("/api/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user, HttpServletRequest request) {
        accounts.delete(user.id());
        request.getSession().invalidate(); // as signing out does: the cookie goes
    }
}
