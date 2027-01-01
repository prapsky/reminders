package app.reminders.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.reminders.application.reminder.ReminderRepository;
import app.reminders.domain.Refusal;
import app.reminders.domain.account.Credentials;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class AccountServiceTest {
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final Instant UNTIL = NOW.plus(Duration.ofMinutes(15));
    private static final String ADDRESS = "127.0.0.1";

    private final UserRepository users = mock(UserRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final ReminderRepository reminders = mock(ReminderRepository.class);
    private final SignInFailureRepository failures = mock(SignInFailureRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final AccountService service = new AccountService(
            users, sessions, reminders, failures, passwords,
            new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, ZoneOffset.UTC));
    private final Credentials dewi = new Credentials("dewi@example.com", "abcd1234");

    @BeforeEach
    void theAddressIsBelowTheLimit() {
        when(failures.count(ADDRESS, "sign-up", 20, NOW, UNTIL)).thenReturn(true);
    }

    @Test
    void overTheLimitNothingIsHashedOrStored() {
        when(failures.count(ADDRESS, "sign-up", 20, NOW, UNTIL)).thenReturn(false);
        when(failures.expiresAt(ADDRESS, "sign-up")).thenReturn(NOW.plusSeconds(60));

        assertThatThrownBy(() -> service.signUp(dewi, ADDRESS))
                .isInstanceOfSatisfying(Refusal.TooManyAttempts.class, e -> assertThat(e.wait).hasSeconds(60));

        verifyNoInteractions(passwords, users);
    }

    @Test
    void onlyTheHashOfThePasswordIsStored() {
        when(passwords.encode("abcd1234")).thenReturn("hash");
        when(users.create("dewi@example.com", "hash")).thenReturn(Optional.of(7L));

        assertThat(service.signUp(dewi, ADDRESS)).isEqualTo(7);
    }

    @Test
    void anEmailThatHasAnAccountIsRefused() {
        assertThatThrownBy(() -> service.signUp(dewi, ADDRESS)).isInstanceOf(Refusal.EmailTaken.class);
    }

    @Test
    void theEmailOfTheUserIsReturnedAndAUserWhoIsGoneIsSignedOut() {
        when(users.findEmail(7)).thenReturn(Optional.of("dewi@example.com"));

        assertThat(service.email(7)).isEqualTo("dewi@example.com");
        assertThatThrownBy(() -> service.email(8)).isInstanceOf(Refusal.SessionEnded.class);
    }

    @Test
    void thePasswordHasChangedForAnotherVersionAndForAUserWhoIsGone() {
        when(users.findPasswordVersion(7)).thenReturn(Optional.of(3));

        assertThat(service.passwordChanged(7, 3)).isFalse();
        assertThat(service.passwordChanged(7, 2)).isTrue();
        assertThat(service.passwordChanged(8, 0)).isTrue();
    }
}
