package app.reminders.application.account;

import app.reminders.application.reminder.ReminderRepository;
import app.reminders.domain.Refusal;
import app.reminders.domain.account.Credentials;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountService implements AccountUseCase {
    private final UserRepository users;
    private final SessionRepository sessions;
    private final ReminderRepository reminders;
    private final SignInFailureRepository failures;
    private final PasswordEncoder passwords;

    AccountService(
            UserRepository users,
            SessionRepository sessions,
            ReminderRepository reminders,
            SignInFailureRepository failures,
            PasswordEncoder passwords) {
        this.users = users;
        this.sessions = sessions;
        this.reminders = reminders;
        this.failures = failures;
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

    @Override
    public boolean passwordChanged(long userId, int passwordVersion) {
        return !users.findPasswordVersion(userId).equals(Optional.of(passwordVersion));
    }

    /** Locks in the order others take them, and the sessions before the user as signing out does. */
    @Override
    @Transactional
    public void delete(long userId) {
        users.lock(userId);
        reminders.lockAll(userId);
        sessions.deleteOfUser(userId);
        failures.forgetUser(userId);
        users.delete(userId);
    }
}
