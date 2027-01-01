package app.reminders.application.account;

import app.reminders.application.reminder.ReminderRepository;
import app.reminders.domain.Refusal;
import app.reminders.domain.account.Credentials;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class AccountService implements AccountUseCase {
    private static final int SIGN_UPS_PER_ADDRESS = 20;
    private static final Duration WAIT = Duration.ofMinutes(15);
    /** Takes the place of the email in the counts; no email looks like it. */
    private static final String SIGN_UP = "sign-up";

    private final UserRepository users;
    private final SessionRepository sessions;
    private final ReminderRepository reminders;
    private final SignInFailureRepository failures;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final Clock clock;

    AccountService(
            UserRepository users,
            SessionRepository sessions,
            ReminderRepository reminders,
            SignInFailureRepository failures,
            PasswordEncoder passwords,
            TransactionTemplate transaction,
            Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.reminders = reminders;
        this.failures = failures;
        this.passwords = passwords;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public String email(long userId) {
        return users.findEmail(userId).orElseThrow(Refusal.SessionEnded::new);
    }

    @Override
    public long signUp(Credentials credentials, String address) {
        countSignUp(address);
        return users.create(credentials.email(), passwords.encode(credentials.password()))
                .orElseThrow(Refusal.EmailTaken::new);
    }

    /** A taken email counts too: otherwise one address could ask for any number of emails who has an account. */
    private void countSignUp(String address) {
        Instant now = clock.instant();
        failures.deleteExpired(now);
        // one transaction, so that the count refused on is still there to read the wait from
        transaction.executeWithoutResult(status -> {
            if (!failures.count(address, SIGN_UP, SIGN_UPS_PER_ADDRESS, now, now.plus(WAIT))) {
                throw new Refusal.TooManyAttempts(Duration.between(now, failures.expiresAt(address, SIGN_UP)));
            }
        });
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
