package app.reminders;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Reset links by mail (PLAN.md decisions 46 and 47). A token is in the mail and nowhere else. */
@Service
class PasswordResetService implements PasswordResetUseCase {
    private static final Duration LIFETIME = Duration.ofHours(1);
    private static final int LINKS_PER_ACCOUNT = 3; // within one lifetime
    private static final int REQUESTS_PER_ADDRESS = 20; // within the same time
    private static final String SUBJECT = "Set a new password";
    private static final String TEXT = """
            Someone asked to set a new password for your Reminders account.

            Open this link to choose a new password:
            %s/reset-password#token=%s

            The link works once, for 1 hour.

            If you did not ask for this, you can ignore this email. Your password stays the same.
            """;

    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordResetRepository links;
    private final ResetRequestRepository requests;
    private final ReminderRepository reminders;
    private final SignInFailureRepository failures;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final MailQueue queue;
    private final MailGateway mailer;
    private final SiteSettings site;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    PasswordResetService(
            UserRepository users,
            SessionRepository sessions,
            PasswordResetRepository links,
            ResetRequestRepository requests,
            ReminderRepository reminders,
            SignInFailureRepository failures,
            PasswordEncoder passwords,
            TransactionTemplate transaction,
            MailQueue queue,
            MailGateway mailer,
            SiteSettings site,
            Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.links = links;
        this.requests = requests;
        this.reminders = reminders;
        this.failures = failures;
        this.passwords = passwords;
        this.transaction = transaction;
        this.queue = queue;
        this.mailer = mailer;
        this.site = site;
        this.clock = clock;
    }

    /** All that depends on the account happens later, so that the reply takes the same time for every email. */
    @Override
    public void requestLink(String email, String address) {
        Instant now = clock.instant();
        links.deleteExpired(now);
        requests.deleteExpired(now);
        boolean counted = transaction.execute(status -> {
            requests.lock(address);
            return requests.count(address, now, now.plus(LIFETIME), REQUESTS_PER_ADDRESS);
        });
        if (counted) {
            queue.submit(() -> mailLink(email));
        }
    }

    private void mailLink(String email) {
        var user = users.findByEmail(email).orElse(null);
        if (user == null) {
            return;
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        boolean stored = transaction.execute(status -> users.lock(user.id())
                && links.create(hash(token), user.id(), now, now.plus(LIFETIME), LINKS_PER_ACCOUNT));
        if (stored) {
            mailer.send(user.email(), SUBJECT, TEXT.formatted(site.url(), token));
        }
    }

    /**
     * The password is hashed before the transaction, and only for a link that works. The locks come in the order a
     * deletion of the account takes them, so that the two cannot deadlock.
     */
    @Override
    public void reset(String token, String password) {
        byte[] hash = hash(token);
        long userId = links.findUser(hash, clock.instant()).orElseThrow(Refusal.LinkNotValid::new);
        String passwordHash = passwords.encode(password);
        transaction.executeWithoutResult(status -> {
            if (!users.lock(userId)) {
                throw new Refusal.LinkNotValid();
            }
            reminders.lockAll(userId);
            if (!links.use(hash, clock.instant())) {
                throw new Refusal.LinkNotValid();
            }
            users.setPassword(userId, passwordHash);
            sessions.deleteOfUser(userId);
            links.useAll(userId);
            failures.forgetUser(userId);
        });
    }

    /** A token is 256 random bits, so one fast hash is enough: there is nothing to guess from it. */
    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
