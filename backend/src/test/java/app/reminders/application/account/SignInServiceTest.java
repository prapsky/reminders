package app.reminders.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

class SignInServiceTest {
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final Instant UNTIL = NOW.plus(Duration.ofMinutes(15));
    private static final String ADDRESS = "127.0.0.1";
    private static final String EMAIL = "dewi@example.com";

    private final UserRepository users = mock(UserRepository.class);
    private final SignInFailureRepository failures = mock(SignInFailureRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final Credentials dewi = new Credentials(EMAIL, "abcd1234");
    private SignInService service;

    @BeforeEach
    void allCountsAreBelowTheirLimit() {
        when(passwords.encode(any())).thenReturn("no-ones-hash");
        when(failures.count(ADDRESS, "", 50, NOW, UNTIL)).thenReturn(true);
        when(failures.count(ADDRESS, EMAIL, 5, NOW, UNTIL)).thenReturn(true);
        service = new SignInService(
                users, failures, passwords, new TransactionTemplate(transactions), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void account() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(new UserRepository.User(7, EMAIL, "hash", 3)));
    }

    @Test
    void theAttemptIsCountedBeforeThePasswordIsLookedAtAndTakenBackWhenItIsRight() {
        account();
        when(passwords.matches("abcd1234", "hash")).thenReturn(true);

        assertThat(service.check(dewi, ADDRESS)).isEqualTo(new SignInUseCase.SignedInUser(7, EMAIL, 3));

        var order = inOrder(failures, transactions, passwords);
        order.verify(failures).deleteExpired(NOW);
        order.verify(failures).count(ADDRESS, "", 50, NOW, UNTIL);
        order.verify(failures).count(ADDRESS, EMAIL, 5, NOW, UNTIL);
        order.verify(transactions).commit(any());
        order.verify(passwords).matches("abcd1234", "hash");
        order.verify(failures).forget(ADDRESS, EMAIL);
        order.verify(failures).uncount(ADDRESS, "");
    }

    @Test
    void aWrongPasswordStaysCounted() {
        account();

        assertThatThrownBy(() -> service.check(dewi, ADDRESS)).isInstanceOf(Refusal.WrongCredentials.class);

        verify(failures, never()).forget(any(), any());
        verify(failures, never()).uncount(any(), any());
    }

    @Test
    void anUnknownEmailIsCheckedAgainstAHashAllTheSame() {
        when(passwords.matches("abcd1234", "no-ones-hash")).thenReturn(true);

        assertThatThrownBy(() -> service.check(dewi, ADDRESS)).isInstanceOf(Refusal.WrongCredentials.class);

        verify(passwords).matches("abcd1234", "no-ones-hash");
    }

    @Test
    void atTheLimitBothCountsAreRolledBackAndTheAccountIsNotRead() {
        when(failures.count(ADDRESS, EMAIL, 5, NOW, UNTIL)).thenReturn(false);
        when(failures.expiresAt(ADDRESS, EMAIL)).thenReturn(NOW.plusSeconds(60));

        var refusal = catchThrowableOfType(Refusal.TooManyAttempts.class, () -> service.check(dewi, ADDRESS));

        assertThat(refusal.wait).isEqualTo(Duration.ofSeconds(60));
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
        verify(users, never()).findByEmail(any());
    }
}
