package app.reminders;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** One notification to one push service. The address came from a browser, so it is checked again before it is called. */
@Component
class PushClient {
    enum Outcome {
        /** Taken by the push service. */
        SENT,
        /** The push service no longer knows the phone. */
        GONE,
        /** May work later. */
        LATER,
        /** Would be refused again. */
        REFUSED
    }

    /** {@code kind} says what happened without naming the phone; {@code retryAfter} is zero when not asked for. */
    record Reply(Outcome outcome, String kind, Duration retryAfter) {
        Reply(Outcome outcome, String kind) {
            this(outcome, kind, Duration.ZERO);
        }
    }

    private static final int MAX_REPLY = 16 * 1024; // only the status is used
    private static final String TTL = String.valueOf(Duration.ofDays(28).toSeconds());

    private final HttpClient http;
    private final PushSettings settings;
    private final Clock clock;
    private final Duration timeout;

    @Autowired
    PushClient(HttpClient pushHttpClient, PushSettings settings, Clock clock) {
        this(pushHttpClient, settings, clock, Duration.ofSeconds(10));
    }

    PushClient(HttpClient http, PushSettings settings, Clock clock, Duration timeout) {
        this.http = http;
        this.settings = settings;
        this.clock = clock;
        this.timeout = timeout;
    }

    Reply send(PushSubscription phone, byte[] message) throws InterruptedException {
        if (!PhoneRequest.isAllowed(phone.endpoint(), settings.allowedHosts())) {
            return new Reply(Outcome.REFUSED, "host not allowed");
        }
        var address = URI.create(phone.endpoint());
        int port = address.getPort() < 0 ? 443 : address.getPort();
        // an entry naming host and port is a push service of our own, such as a fake on this computer
        if (!settings.allowedHosts().contains(address.getHost().toLowerCase(Locale.ROOT) + ":" + port)) {
            // shortcut: the client resolves the name once more, normally from the JVM's cache of 30 s. A name that
            // changed in between would still have to show a certificate for an allowed push host.
            try {
                if (Arrays.stream(InetAddress.getAllByName(address.getHost())).anyMatch(PushClient::isInternal)) {
                    return new Reply(Outcome.REFUSED, "internal address");
                }
            } catch (UnknownHostException e) {
                return new Reply(Outcome.LATER, "unknown host");
            }
        }
        HttpRequest request;
        try {
            String audience = "https://" + address.getRawAuthority();
            request = HttpRequest.newBuilder(address)
                    .header("Authorization", WebPush.authorization(audience, settings, clock.instant()))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", TTL)
                    .header("Urgency", "high")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(
                            WebPush.encrypt(message, phone.p256dh(), phone.auth())))
                    .build();
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return new Reply(Outcome.REFUSED, "not encryptable");
        }
        CompletableFuture<HttpResponse<Void>> call = http.sendAsync(request, info -> new Discard());
        try {
            // over the whole exchange: a request's own timeout ends when the reply's headers arrive
            return reply(call.get(timeout.toMillis(), TimeUnit.MILLISECONDS));
        } catch (TimeoutException e) {
            return new Reply(Outcome.LATER, "no answer in time");
        } catch (ExecutionException e) {
            var cause = e.getCause();
            // the class only: a message may hold the address
            return new Reply(Outcome.LATER,
                    (cause instanceof IOException ? "connection: " : "error: ") + cause.getClass().getSimpleName());
        } finally {
            call.cancel(true);
        }
    }

    private Reply reply(HttpResponse<Void> response) {
        int status = response.statusCode();
        var outcome = status / 100 == 2 ? Outcome.SENT
                : status == 404 || status == 410 ? Outcome.GONE
                // 401 and 403 say our key or contact is wrong, not the phone
                : status == 401 || status == 403 || status == 408 || status == 429 || status >= 500 ? Outcome.LATER
                : Outcome.REFUSED;
        var retryAfter = response.headers().firstValue("Retry-After").map(this::wait).orElse(Duration.ZERO);
        return new Reply(outcome, "status " + status, retryAfter);
    }

    /** Seconds or a date; zero when it is neither. */
    private Duration wait(String retryAfter) {
        String value = retryAfter.strip();
        if (value.matches("[0-9]{1,9}")) {
            return Duration.ofSeconds(Long.parseLong(value));
        }
        try {
            Instant at = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            return Duration.between(clock.instant(), at);
        } catch (DateTimeParseException e) {
            return Duration.ZERO;
        }
    }

    static boolean isInternal(InetAddress address) {
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 0xff;
        boolean special = bytes.length == 4
                // "this network", shared carrier space, reserved and broadcast
                ? first == 0 || first == 100 && (bytes[1] & 0xc0) == 64 || first >= 240
                : (first & 0xfe) == 0xfc; // unique local
        return special || address.isLoopbackAddress() || address.isAnyLocalAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress();
    }

    /** Reads the reply's body away, and stops at {@link #MAX_REPLY} bytes. */
    private static final class Discard implements HttpResponse.BodySubscriber<Void> {
        private final CompletableFuture<Void> done = new CompletableFuture<>();
        private Flow.Subscription subscription;
        private long read;

        @Override
        public CompletionStage<Void> getBody() {
            return done;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            for (ByteBuffer buffer : buffers) {
                read += buffer.remaining();
            }
            if (read > MAX_REPLY) {
                subscription.cancel();
                done.complete(null);
            }
        }

        @Override
        public void onError(Throwable e) {
            done.completeExceptionally(e);
        }

        @Override
        public void onComplete() {
            done.complete(null);
        }
    }
}
