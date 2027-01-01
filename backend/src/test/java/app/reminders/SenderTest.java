package app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** The sender on a real PostgreSQL, against a fake push service, with a clock that the test sets. */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class SenderTest {
    private static final Instant DUE = Instant.parse("2027-03-10T09:00:00Z");
    private static final FakePushService PUSH = FakePushService.shared();

    private static final class SetClock extends Clock {
        volatile Instant now = DUE;

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    @Autowired
    ReminderRepository reminders;

    @Autowired
    JdbcClient db;

    @MockitoSpyBean
    DeliveryRepository deliveries;

    @Autowired
    PhoneRepository phones;

    @Autowired
    PushSettings settings;

    @Autowired
    ApplicationContext context;

    private final SetClock clock = new SetClock();
    private final List<Sender> senders = new ArrayList<>();

    @BeforeEach
    void emptyTables() {
        TestPostgres.emptyTables(db);
    }

    @AfterEach
    void release() {
        PUSH.reset();
        senders.forEach(Sender::close);
    }

    private PushSettings allowing(String... hosts) {
        return new PushSettings(settings.publicKey(), settings.privateKey(), settings.subject(), List.of(hosts));
    }

    private Sender sender(int most, int perHost, int claimAtOnce, Duration timeout) {
        var push = new PushClient(PUSH.client(), allowing(PUSH.host(), PUSH.secondHost()), clock, timeout);
        var sender = new Sender(deliveries, phones, push, clock, most, perHost, claimAtOnce);
        senders.add(sender);
        return sender;
    }

    private Sender sender() {
        return sender(200, 75, 25, Duration.ofSeconds(10));
    }

    private void session(String key, long user, Instant expires) {
        db.sql("INSERT INTO spring_session VALUES (:key, :key, 0, 0, 100, :expires, :user)")
                .param("key", key).param("expires", expires.toEpochMilli()).param("user", String.valueOf(user))
                .update();
    }

    private long user(String name) {
        return db.sql("INSERT INTO users (email, password_hash) VALUES (:email, 'x') RETURNING id")
                .param("email", name + "@example.com")
                .query(Long.class)
                .single();
    }

    private long reminder(long user, String title, String description, Instant due) {
        return db.sql("""
                        INSERT INTO reminders (user_id, title, description, due_at)
                        VALUES (:user, :title, :description, :due) RETURNING id""")
                .param("user", user).param("title", title).param("description", description)
                .param("due", due.atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .single();
    }

    /** A signed-in phone of this user, on the fake service. */
    private FakePushService.Phone phone(long user, String session) {
        return phone(user, session, PUSH.newPhone());
    }

    private FakePushService.Phone phone(long user, String session, FakePushService.Phone phone) {
        session(session, user, DUE.plus(Duration.ofDays(100)));
        phones.insert(session, new PushSubscription(phone.endpoint, phone.p256dh, phone.auth));
        return phone;
    }

    private long count(String table) {
        return db.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private void at(Instant now) {
        clock.now = now;
    }

    @Test
    void nothingIsSentBeforeTheDueTimeAndOnceFromThen(CapturedOutput output) {
        long ani = user("ani");
        var first = phone(ani, "one");
        var second = phone(ani, "two");
        var other = phone(user("budi"), "three");
        long id = reminder(ani, "Dentist", "Bring the card", DUE);
        reminder(ani, "Bank", null, DUE);
        var sender = sender();

        at(DUE.minusSeconds(1));
        sender.sendDue();
        assertThat(first.received()).isEmpty();

        at(DUE);
        sender.sendDue();
        at(DUE.plusSeconds(3600));
        sender.sendDue();

        for (var phone : List.of(first, second)) {
            assertThat(phone.received()).extracting(FakePushService.Message::title)
                    .containsExactlyInAnyOrder("Dentist", "Bank");
        }
        assertThat(first.received()).filteredOn(m -> m.title().equals("Dentist")).singleElement().satisfies(m -> {
            assertThat(m.body()).isEqualTo("Bring the card");
            assertThat(m.tag()).isEqualTo("reminder-" + id + "-" + DUE.getEpochSecond());
            assertThat(m.headers()).containsEntry("TTL", "2419200").containsEntry("Urgency", "high")
                    .containsEntry("Content-Encoding", "aes128gcm");
        });
        assertThat(first.received()).filteredOn(m -> m.title().equals("Bank")).singleElement()
                .satisfies(m -> assertThat(m.body()).isNull());
        assertThat(other.received()).isEmpty();
        assertThat(count("deliveries")).isZero();
        assertThat(output.getAll()).doesNotContain("Notifications not delivered");
    }

    @Test
    void aReminderIsSentAtItsMomentInTheZoneItWasMadeIn() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        // 16:00 in Jakarta is 09:00 UTC; the phone's or the user's zone later on has no say
        var input = new ReminderRequest("Dentist", null, "2027-03-10", "16:00", "Asia/Jakarta")
                .toInput(DUE.minusSeconds(3600));
        context.getBean(ReminderUseCase.class).create(ani, input, null);
        var sender = sender();

        at(DUE.minusSeconds(1));
        sender.sendDue();
        assertThat(phone.received()).isEmpty();
        at(DUE);
        sender.sendDue();

        assertThat(phone.received()).hasSize(1);
    }

    @Test
    void aNewDueTimeIsSentAgain() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        long id = reminder(ani, "Dentist", null, DUE);
        var sender = sender();
        sender.sendDue();

        var later = DUE.plusSeconds(60);
        move(id, later);
        sender.sendDue();
        assertThat(phone.received()).hasSize(1);
        at(later);
        sender.sendDue();

        assertThat(phone.received()).extracting(FakePushService.Message::tag).doesNotHaveDuplicates().hasSize(2);
    }

    /** A repeated create is a change of that reminder, also after the first one was sent. */
    @Test
    void aRepeatedCreateIsSentAgainOnlyForANewDueTime() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        var requestId = UUID.randomUUID();
        reminders.create(ani, new ReminderInput("Dentist", null, DUE), requestId);
        var sender = sender();
        sender.sendDue();

        reminders.create(ani, new ReminderInput("Dentist again", null, DUE), requestId);
        sender.sendDue();
        assertThat(phone.received()).hasSize(1);
        var later = DUE.plusSeconds(60);
        reminders.create(ani, new ReminderInput("Dentist", null, later), requestId);
        at(later);
        sender.sendDue();

        assertThat(phone.received()).extracting(FakePushService.Message::tag).doesNotHaveDuplicates().hasSize(2);
        assertThat(count("reminders")).isEqualTo(1);
    }

    @Test
    void aDeliveryWaitingForAnotherAttemptIsNotSentAtTheOldMoment() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        phone.answer(503);
        long id = reminder(ani, "Dentist", null, DUE);
        var sender = sender();
        sender.sendDue();
        phone.answer(201);
        var later = DUE.plusSeconds(3600);
        move(id, later);

        at(DUE.plus(Sender.WAITS.getFirst()));
        sender.sendDue();
        assertThat(phone.received()).hasSize(1); // only the attempt made before the change
        assertThat(count("deliveries")).isZero();
        at(later);
        sender.sendDue();

        assertThat(phone.received()).extracting(FakePushService.Message::tag)
                .containsExactly("reminder-" + id + "-" + DUE.getEpochSecond(),
                        "reminder-" + id + "-" + later.getEpochSecond());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "UPDATE reminders SET due_at = due_at + interval '1 hour'",
        "DELETE FROM reminders",
        "DELETE FROM spring_session",
        "UPDATE spring_session SET expiry_time = 0",
        "DELETE FROM phones"
    })
    void whatStopsHoldingBetweenClaimingAndSendingIsNotSent(String change) {
        long ani = user("ani");
        var phone = phone(ani, "one");
        reminder(ani, "Dentist", null, DUE);
        afterClaiming(change);

        sender().sendDue();

        assertThat(phone.received()).isEmpty();
        assertThat(count("deliveries")).isZero();
    }

    @Test
    void aTitleChangedAfterClaimingIsTheOneSent() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        reminder(ani, "Dentist", null, DUE);
        afterClaiming("UPDATE reminders SET title = 'Doctor'");

        sender().sendDue();

        assertThat(phone.received()).extracting(FakePushService.Message::title).containsExactly("Doctor");
    }

    @Test
    void aTimeChangedAndChangedBackBeforeItIsDueNotifiesOnce() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        long id = reminder(ani, "Dentist", null, DUE);
        var sender = sender();
        at(DUE.minusSeconds(60));
        move(id, DUE.plusSeconds(3600));
        sender.sendDue();
        move(id, DUE);
        sender.sendDue();

        at(DUE);
        sender.sendDue();
        at(DUE.plusSeconds(7200));
        sender.sendDue();

        assertThat(phone.received()).hasSize(1);
    }

    private void move(long reminder, Instant due) {
        db.sql("UPDATE reminders SET due_at = :due WHERE id = :id")
                .param("due", due.atOffset(ZoneOffset.UTC)).param("id", reminder).update();
    }

    /** Runs the statement once, right after the first batch is claimed and before any of it is sent. */
    private void afterClaiming(String sql) {
        var done = new AtomicBoolean();
        doAnswer(call -> {
            var claimed = (List<?>) call.callRealMethod();
            if (!claimed.isEmpty() && done.compareAndSet(false, true)) {
                db.sql(sql).update();
            }
            return claimed;
        }).when(deliveries).claim(any(), any(), anyInt(), any());
    }

    @Test
    void twoSendersAtOnceSendEachOnce() {
        long ani = user("ani");
        var all = new ArrayList<FakePushService.Phone>();
        for (int i = 0; i < 5; i++) {
            all.add(phone(ani, "s" + i));
        }
        for (int i = 0; i < 20; i++) {
            reminder(ani, "r" + i, null, DUE);
        }
        var one = sender(8, 8, 3, Duration.ofSeconds(10));
        var two = sender(8, 8, 3, Duration.ofSeconds(10));

        var both = CompletableFuture.allOf(
                CompletableFuture.runAsync(one::sendDue), CompletableFuture.runAsync(two::sendDue));
        both.orTimeout(30, TimeUnit.SECONDS).join();

        for (var phone : all) {
            assertThat(phone.received()).hasSize(20).extracting(FakePushService.Message::tag).doesNotHaveDuplicates();
        }
    }

    @Test
    void aSenderThatDiesBetweenClaimingAndSendingMissesNothing() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        reminder(ani, "Dentist", null, DUE);
        deliveries.queueDue(DUE, 10);
        assertThat(deliveries.claim(DUE, DUE.plus(Sender.CLAIM), 10, List.of())).hasSize(1); // and no more

        var restarted = sender();
        restarted.sendDue();
        assertThat(phone.received()).isEmpty(); // the claim still holds
        at(DUE.plus(Sender.CLAIM));
        restarted.sendDue();

        assertThat(phone.received()).hasSize(1);
        assertThat(Sender.CLAIM).isLessThan(Duration.ofMinutes(1));
    }

    @Test
    void aSenderThatDiesBetweenSendingAndRecordingSendsAgainWithTheSameTag() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        reminder(ani, "Dentist", null, DUE);
        doThrow(new IllegalStateException("the process dies here")).when(deliveries).delete(any());
        sender().sendDue();
        doCallRealMethod().when(deliveries).delete(any());

        at(DUE.plus(Sender.CLAIM));
        sender().sendDue();

        assertThat(phone.received()).hasSize(2).extracting(FakePushService.Message::tag).containsOnly(
                phone.received().getFirst().tag());
        assertThat(count("deliveries")).isZero();
    }

    @Test
    void whatCameDueWhileNoSenderRanIsSentByTheNextOne() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        for (int i = 0; i < 3; i++) {
            reminder(ani, "r" + i, null, DUE.plusSeconds(i));
        }

        at(DUE.plus(Duration.ofDays(3)));
        sender().sendDue();

        assertThat(phone.received()).hasSize(3);
    }

    @Test
    void aPhoneAllowedLaterGetsNoOldReminderAndAnExpiredSessionGetsNone() {
        long ani = user("ani");
        session("expired", ani, DUE);
        var expired = PUSH.newPhone();
        phones.insert("expired", new PushSubscription(expired.endpoint, expired.p256dh, expired.auth));
        reminder(ani, "Dentist", null, DUE);
        var sender = sender();
        sender.sendDue();

        var late = phone(ani, "late");
        sender.sendDue();

        assertThat(expired.received()).isEmpty();
        assertThat(late.received()).isEmpty();
    }

    @Test
    void theMigrationLeavesRemindersAlreadyPastAlone() {
        var schema = "v5";
        var source = context.getBean(javax.sql.DataSource.class);
        var flyway = org.flywaydb.core.Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema);
        try {
            flyway.target("5").load().migrate();
            db.sql("INSERT INTO v5.users (email, password_hash) VALUES ('a@example.com', 'x')").update();
            db.sql("""
                    INSERT INTO v5.reminders (user_id, title, due_at)
                    VALUES (1, 'past', now() - interval '1 day'), (1, 'ahead', now() + interval '1 day')""")
                    .update();

            flyway.target("latest").load().migrate();

            assertThat(db.sql("SELECT title FROM v5.reminders WHERE handled_due_at IS DISTINCT FROM due_at")
                    .query(String.class).list()).containsExactly("ahead");
        } finally {
            db.sql("DROP SCHEMA IF EXISTS v5 CASCADE").update();
        }
    }

    @Test
    void noTransactionAndNoLockIsHeldWhileSending() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        reminder(ani, "Dentist", null, DUE);
        var locked = new ArrayList<Object>();
        phone.meanwhile(message -> {
            // each fails at once if the row is locked
            for (String table : List.of("deliveries", "reminders", "phones", "spring_session")) {
                locked.addAll(db.sql("SELECT 1 FROM " + table + " FOR UPDATE NOWAIT").query(Integer.class).list());
            }
            locked.add(db.sql("SELECT count(*) FROM pg_stat_activity WHERE state = 'idle in transaction'")
                    .query(Long.class).single());
        });

        sender().sendDue();

        assertThat(locked).containsExactly(1, 1, 1, 1, 0L);
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 410})
    void aPhoneTheServiceCallsGoneIsRemoved(int status, CapturedOutput output) {
        long ani = user("ani");
        var gone = phone(ani, "one");
        var kept = phone(ani, "two");
        gone.answer(status);
        reminder(ani, "Dentist", "secret-description", DUE);

        sender().sendDue();

        assertThat(db.sql("SELECT endpoint FROM phones").query(String.class).list()).containsExactly(kept.endpoint);
        assertThat(count("deliveries")).isZero();
        assertThat(output.getAll())
                .contains("1 x status " + status + " at " + PUSH.host() + ", phone removed")
                .doesNotContain(gone.endpoint.substring(gone.endpoint.indexOf("/phone/")), gone.auth, gone.p256dh,
                        "Dentist", "secret-description");
    }

    @Test
    void aPhoneThatSubscribedAnewWhileItsOldAddressWasTriedGetsTheMessage() {
        long ani = user("ani");
        var old = phone(ani, "one");
        var renewed = PUSH.newPhone();
        old.answer(410);
        old.meanwhile(message -> db.sql("UPDATE phones SET endpoint = :e, p256dh = :p, auth = :a")
                .param("e", renewed.endpoint).param("p", renewed.p256dh).param("a", renewed.auth).update());
        reminder(ani, "Dentist", null, DUE);

        sender().sendDue();

        assertThat(renewed.received()).hasSize(1);
        assertThat(count("phones")).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 408, 429, 500, 503}) // 401 and 403: our key or contact is wrong, not the phone
    void aServiceThatCannotTakeItNowIsTriedAgainWithGrowingWaitsAndGivenUp(int status, CapturedOutput output) {
        long ani = user("ani");
        var phone = phone(ani, "one");
        phone.answer(status);
        reminder(ani, "Dentist", null, DUE);
        var sender = sender();
        sender.sendDue();

        var now = DUE;
        int tries = 1;
        for (Duration wait : Sender.WAITS) {
            at(now.plus(wait).minusSeconds(1));
            sender.sendDue();
            assertThat(phone.received()).hasSize(tries);
            now = now.plus(wait);
            at(now);
            sender.sendDue();
            assertThat(phone.received()).hasSize(++tries);
        }
        at(now.plus(Duration.ofDays(10)));
        sender.sendDue();

        assertThat(phone.received()).hasSize(11);
        assertThat(count("deliveries")).isZero();
        assertThat(count("phones")).isEqualTo(1);
        assertThat(output.getAll()).contains("1 x status " + status + " at " + PUSH.host() + ", given up");
    }

    @ParameterizedTest
    @ValueSource(strings = {"120", "Wed, 10 Mar 2027 09:02:00 GMT"})
    void retryAfterIsRespected(String retryAfter) {
        long ani = user("ani");
        var phone = phone(ani, "one");
        phone.answer(429, Map.of("Retry-After", retryAfter));
        reminder(ani, "Dentist", null, DUE);
        var sender = sender();
        sender.sendDue();
        phone.answer(201);

        at(DUE.plusSeconds(119));
        sender.sendDue();
        assertThat(phone.received()).hasSize(1);
        at(DUE.plusSeconds(120));
        sender.sendDue();

        assertThat(phone.received()).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 307, 400, 413})
    void anotherRefusalIsNotRepeatedAndNoRedirectIsFollowed(int status) {
        long ani = user("ani");
        var phone = phone(ani, "one");
        var elsewhere = PUSH.newPhone();
        phone.answer(status, Map.of("Location", elsewhere.endpoint));
        reminder(ani, "Dentist", null, DUE);
        var sender = sender();

        sender.sendDue();
        at(DUE.plus(Duration.ofDays(5)));
        sender.sendDue();

        assertThat(phone.received()).hasSize(1);
        assertThat(elsewhere.received()).isEmpty();
        assertThat(count("deliveries")).isZero();
        assertThat(count("phones")).isEqualTo(1);
    }

    @Test
    void aServiceThatDoesNotAnswerHoldsUpNoOther() {
        long ani = user("ani");
        var dead = new ArrayList<FakePushService.Phone>();
        // more for the dead service than there are places
        for (int i = 0; i < 6; i++) {
            var phone = phone(ani, "dead" + i);
            phone.hang();
            dead.add(phone);
        }
        var alive = phone(user("budi"), "alive", PUSH.newPhone(PUSH.secondHost()));
        reminder(ani, "slow", null, DUE);
        long budi = db.sql("SELECT id FROM users WHERE email = 'budi@example.com'").query(Long.class).single();
        reminder(budi, "quick", null, DUE.plusSeconds(1)); // behind all of them in the queue
        at(DUE.plusSeconds(1));
        var deliveredWhileDeadHung = new CompletableFuture<Integer>();
        alive.meanwhile(message -> deliveredWhileDeadHung.complete(
                dead.stream().mapToInt(phone -> phone.received().size()).sum()));

        sender(4, 2, 1, Duration.ofSeconds(3)).sendDue();

        assertThat(alive.received()).hasSize(1);
        // only the two places the dead host may have were taken when the other message arrived
        assertThat(deliveredWhileDeadHung.join()).isLessThanOrEqualTo(2);
        assertThat(count("deliveries")).isEqualTo(6); // all to be tried again
    }

    @Test
    void aHostWithNothingUnderWayIsNotKeptInMemory() {
        long ani = user("ani");
        phone(ani, "one");
        phone(ani, "two", PUSH.newPhone(PUSH.secondHost()));
        reminder(ani, "Dentist", null, DUE);
        var sender = sender();

        sender.sendDue();

        assertThat(count("deliveries")).isZero();
        assertThat(sender.sending).isEmpty();
    }

    @Test
    void aReplyThatIsTooLongIsNotReadToTheEnd() {
        long ani = user("ani");
        var phone = phone(ani, "one");
        phone.answerWithBody(201, 5_000_000);
        reminder(ani, "Dentist", null, DUE);

        sender().sendDue();

        assertThat(phone.received()).hasSize(1);
        assertThat(count("deliveries")).isZero();
    }

    @Test
    void anAddressThatIsNotAllowedIsNotCalled(CapturedOutput output) throws Exception {
        var phone = PUSH.newPhone();
        var subscription = new PushSubscription(phone.endpoint, phone.p256dh, phone.auth);
        byte[] message = WebPush.message("t", null, "t");

        // not on the list
        assertThat(client("fcm.googleapis.com").send(subscription, message).kind()).isEqualTo("host not allowed");
        // on the list by name only, and it leads to this computer
        var local = new PushSubscription("https://localhost/x", phone.p256dh, phone.auth);
        assertThat(client("localhost").send(local, message).kind()).isEqualTo("internal address");
        var literal = new PushSubscription("https://127.0.0.1/x", phone.p256dh, phone.auth);
        assertThat(client("127.0.0.1").send(literal, message).kind()).isEqualTo("internal address");
        var plain = new PushSubscription(phone.endpoint.replace("https:", "http:"), phone.p256dh, phone.auth);
        assertThat(client(PUSH.host()).send(plain, message).kind()).isEqualTo("host not allowed");
        assertThat(phone.received()).isEmpty();
        assertThat(client(PUSH.host()).send(subscription, message).outcome()).isEqualTo(PushClient.Outcome.SENT);
        // nothing listens there: may work later, and the kind names no address
        var closed = new PushSubscription("https://localhost:1/secret-path", phone.p256dh, phone.auth);
        assertThat(client("localhost:1").send(closed, message))
                .isEqualTo(new PushClient.Reply(PushClient.Outcome.LATER, "connection: ConnectException"));
    }

    private PushClient client(String allowed) {
        return new PushClient(PUSH.client(), allowing(allowed), clock, Duration.ofSeconds(5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0",
        "100.64.0.1", "255.255.255.255", "224.0.0.1", "::1", "::", "fe80::1", "fd00::1", "::ffff:10.0.0.1"})
    void privateLoopbackAndLinkLocalAddressesAreInternal(String address) throws Exception {
        assertThat(PushClient.isInternal(InetAddress.getByName(address))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"142.250.4.95", "17.57.144.1", "100.128.0.1", "2404:6800:4003::5f"})
    void publicAddressesAreNot(String address) throws Exception {
        assertThat(PushClient.isInternal(InetAddress.getByName(address))).isFalse();
    }

    @Test
    void theApplicationDoesNotSendByItselfInTests() {
        assertThat(context.getBeansOfType(SenderSchedule.class)).isEmpty();
    }
}
