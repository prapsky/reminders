package app.reminders.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.reminders.application.reminder.ReminderRepository;
import app.reminders.domain.Refusal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class PasswordResetServiceTest {
    private static final Instant NOW = Instant.parse("2027-01-11T09:00:00Z");
    private static final Instant UNTIL = Instant.parse("2027-01-11T10:00:00Z");
    private static final String ADDRESS = "127.0.0.1";

    private final UserRepository users = mock(UserRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final PasswordResetRepository links = mock(PasswordResetRepository.class);
    private final ResetRequestRepository requests = mock(ResetRequestRepository.class);
    private final ReminderRepository reminders = mock(ReminderRepository.class);
    private final SignInFailureRepository failures = mock(SignInFailureRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final MailQueue queue = mock(MailQueue.class);
    private final MailGateway mailer = mock(MailGateway.class);
    private final List<Runnable> queued = new ArrayList<>();
    private final PasswordResetService service = new PasswordResetService(users, sessions, links, requests, reminders,
            failures, passwords, new TransactionTemplate(transactions), queue, mailer,
            () -> "https://reminders.example.com", Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void keepWhatIsQueued() {
        doAnswer(call -> queued.add(call.getArgument(0))).when(queue).submit(any());
    }

    private void request() {
        when(requests.count(ADDRESS, NOW, UNTIL, 20)).thenReturn(true);
        service.requestLink("DEWI@example.com", ADDRESS);
    }

    @Test
    void theRequestIsCountedUnderALockAndTheAccountIsNotLookedAtBeforeTheReply() {
        request();

        var order = inOrder(requests, transactions, queue);
        order.verify(requests).lock(ADDRESS);
        order.verify(requests).count(ADDRESS, NOW, UNTIL, 20);
        order.verify(transactions).commit(any());
        order.verify(queue).submit(any());
        verifyNoInteractions(users, mailer);
    }

    @Test
    void overTheLimitNothingIsQueued() {
        service.requestLink("dewi@example.com", ADDRESS);

        verifyNoInteractions(queue, users, mailer);
    }

    @Test
    void theLinkIsStoredUnderTheUsersLockAndMailedToTheStoredAddress() {
        when(users.findByEmail("DEWI@example.com"))
                .thenReturn(Optional.of(new UserRepository.User(7, "dewi@example.com", "hash", 0)));
        when(users.lock(7)).thenReturn(true);
        when(links.create(any(), eq(7L), eq(NOW), eq(UNTIL), eq(3))).thenReturn(true);
        request();

        queued.getFirst().run();

        var hash = ArgumentCaptor.forClass(byte[].class);
        var text = ArgumentCaptor.forClass(String.class);
        var order = inOrder(users, links, transactions, mailer);
        order.verify(users).lock(7);
        order.verify(links).create(hash.capture(), eq(7L), eq(NOW), eq(UNTIL), eq(3));
        order.verify(transactions).commit(any());
        order.verify(mailer).send(eq("dewi@example.com"), eq("Set a new password"), text.capture());
        String start = "https://reminders.example.com/reset-password#token=";
        String token = text.getValue().lines().filter(line -> line.startsWith(start)).findFirst().orElseThrow()
                .substring(start.length());
        assertThat(hash.getValue()).isEqualTo(PasswordResetService.hash(token));
    }

    @Test
    void atTheAccountsLimitNoMailGoesOut() {
        when(users.findByEmail(anyString()))
                .thenReturn(Optional.of(new UserRepository.User(7, "dewi@example.com", "hash", 0)));
        when(users.lock(7)).thenReturn(true);
        request();

        queued.getFirst().run();

        verifyNoInteractions(mailer);
    }

    @Test
    void anAccountDeletedMeanwhileGetsNoLink() {
        when(users.findByEmail(anyString()))
                .thenReturn(Optional.of(new UserRepository.User(7, "dewi@example.com", "hash", 0)));
        request();

        queued.getFirst().run();

        verify(links, never()).create(any(), anyLong(), any(), any(), anyInt());
        verifyNoInteractions(mailer);
    }

    @Test
    void aResetLocksAsADeletionDoesAndDoesEverythingInOneTransaction() {
        byte[] hash = PasswordResetService.hash("token");
        when(links.findUser(hash, NOW)).thenReturn(Optional.of(7L));
        when(passwords.encode("new password")).thenReturn("new-hash");
        when(users.lock(7)).thenReturn(true);
        when(links.use(hash, NOW)).thenReturn(true);

        service.reset("token", "new password");

        var order = inOrder(passwords, transactions, users, sessions, reminders, links, failures);
        order.verify(passwords).encode("new password");
        order.verify(transactions).getTransaction(any());
        order.verify(users).lock(7);
        order.verify(reminders).lockAll(7);
        order.verify(links).use(hash, NOW);
        order.verify(users).setPassword(7, "new-hash");
        order.verify(sessions).deleteOfUser(7);
        order.verify(links).useAll(7);
        order.verify(failures).forgetUser(7);
        order.verify(transactions).commit(any());
    }

    @Test
    void aLinkThatDoesNotWorkCostsNoHash() {
        assertThatThrownBy(() -> service.reset("token", "new password")).isInstanceOf(Refusal.LinkNotValid.class);

        verifyNoInteractions(passwords, transactions);
    }

    @Test
    void aLinkUsedMeanwhileChangesNothing() {
        when(links.findUser(any(), eq(NOW))).thenReturn(Optional.of(7L));
        when(users.lock(7)).thenReturn(true);

        assertThatThrownBy(() -> service.reset("token", "new password")).isInstanceOf(Refusal.LinkNotValid.class);

        verify(transactions).rollback(any());
        verify(users, never()).setPassword(anyLong(), any());
        verify(sessions, never()).deleteOfUser(anyLong());
    }
}
