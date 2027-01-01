package app.reminders.adapter.web.account;

import app.reminders.adapter.web.error.ApiException;
import app.reminders.adapter.web.security.CurrentUser;
import app.reminders.adapter.web.security.SignIn;
import app.reminders.application.account.AccountUseCase;
import app.reminders.application.account.MailAddressRule;
import app.reminders.domain.account.Credentials;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Predicate;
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

    private static final int NEW_ACCOUNT_PASSWORD_VERSION = 0;
    record SignUpRequest(String email, String password) {
        Credentials toInput(Predicate<String> mailable) {
            var credentials = new Credentials(email, password);
            var fields = credentials.invalidSignUpFields(mailable);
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
    private final MailAddressRule mailAddresses;
    private final SignIn signIn;
    private final CookieSerializer cookies;

    AccountController(AccountUseCase accounts, SignIn signIn, CookieSerializer cookies,
            MailAddressRule mailAddresses) {
        this.accounts = accounts;
        this.signIn = signIn;
        this.cookies = cookies;
        this.mailAddresses = mailAddresses;
    }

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
        Credentials credentials = body.toInput(mailAddresses::accepts);
        // shortcut: the peer address; behind a proxy, set how the visitor's address is read (PLAN.md decision 23)
        long userId = accounts.signUp(credentials, request.getRemoteAddr());
        signIn.signIn(userId, NEW_ACCOUNT_PASSWORD_VERSION, request, response);
        return new Account(credentials.email());
    }

    @DeleteMapping("/api/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user, HttpServletRequest request) {
        accounts.delete(user.id());
        request.getSession().invalidate();
    }
}
