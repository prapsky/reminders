package app.reminders;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AccountController {
    // shape only: something@domain.tld, without spaces or control characters (PostgreSQL refuses U+0000)
    private static final Pattern EMAIL =
            Pattern.compile("[^@\\p{Z}\\p{C}]+@[^@.\\p{Z}\\p{C}]+(\\.[^@.\\p{Z}\\p{C}]+)+");

    record SignUp(String email, String password) {
        SignUp {
            email = email == null ? "" : email.strip(); // the password is never stripped
            password = password == null ? "" : password;
        }

        /** Field to field code, for every invalid field. */
        Map<String, String> invalidFields() {
            var fields = new LinkedHashMap<String, String>();
            if (email.isEmpty()) {
                fields.put("email", "missing");
            } else if (email.codePointCount(0, email.length()) > 254) {
                fields.put("email", "too_long");
            } else if (!EMAIL.matcher(email).matches()) {
                fields.put("email", "not_valid");
            }
            if (password.isEmpty()) {
                fields.put("password", "missing");
            } else if (password.codePointCount(0, password.length()) < 8) {
                fields.put("password", "too_short");
            } else if (password.getBytes(StandardCharsets.UTF_8).length > 72) { // bcrypt ignores the rest
                fields.put("password", "too_long");
            }
            return fields;
        }

        @Override
        public String toString() {
            return "SignUp"; // Spring prints request bodies at debug level
        }
    }

    record Account(String email) {}

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final SignIn signIn;

    AccountController(UserRepository users, PasswordEncoder passwords, SignIn signIn) {
        this.users = users;
        this.passwords = passwords;
        this.signIn = signIn;
    }

    @PostMapping("/api/account")
    @ResponseStatus(HttpStatus.CREATED)
    Account create(@RequestBody SignUp body, HttpServletRequest request, HttpServletResponse response) {
        var fields = body.invalidFields();
        if (!fields.isEmpty()) {
            throw ApiException.invalid(fields);
        }
        long id = users.create(body.email(), passwords.encode(body.password()))
                .orElseThrow(ApiException::emailTaken);
        signIn.signIn(id, request, response);
        return new Account(body.email());
    }
}
