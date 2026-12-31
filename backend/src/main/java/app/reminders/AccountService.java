package app.reminders;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class AccountService implements AccountUseCase {
    private final UserRepository users;
    private final PasswordEncoder passwords;

    AccountService(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Override
    public String email(long userId) {
        return users.findEmail(userId).orElseThrow(Refusal.SessionEnded::new);
    }

    @Override
    public long signUp(Credentials credentials) {
        return users.create(credentials.email(), passwords.encode(credentials.password()))
                .orElseThrow(Refusal.EmailTaken::new);
    }
}
