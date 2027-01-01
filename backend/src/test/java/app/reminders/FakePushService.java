package app.reminders;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * A push service of our own, on HTTPS on this computer: it gives out phones, takes what is sent to them, checks the
 * VAPID signature and decrypts as a browser would (RFC 8291). The application reaches it when its allowed hosts name
 * {@link #host()} (or {@link #secondHost()}) and it sends with {@link #client()}.
 */
public final class FakePushService {
    /** A notification as the phone reads it; body is null when the message has none. */
    public record Message(String title, String body, String tag, Map<String, String> headers) {}

    private static FakePushService shared;

    private final HttpsServer server;
    private final SSLContext tls;
    private final Map<String, Phone> phones = new ConcurrentHashMap<>();
    private volatile CountDownLatch release = new CountDownLatch(1);

    /** One for the whole test process, on a free port. */
    public static synchronized FakePushService shared() {
        if (shared == null) {
            shared = new FakePushService();
        }
        return shared;
    }

    private FakePushService() {
        try {
            tls = selfSigned();
            server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 1000);
            server.setHttpsConfigurator(new HttpsConfigurator(tls));
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor()); // one that hangs holds up no other
            server.createContext("/", this::take);
            server.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String host() {
        return "localhost:" + server.getAddress().getPort();
    }

    /** The same server under another name, so that the sender sees two push services. */
    public String secondHost() {
        return "127.0.0.1:" + server.getAddress().getPort();
    }

    /** Trusts this server's certificate and follows no redirects, like the application's own. */
    public HttpClient client() {
        return HttpClient.newBuilder().sslContext(tls).connectTimeout(Duration.ofSeconds(5)).build();
    }

    public Phone newPhone() {
        return newPhone(host());
    }

    public Phone newPhone(String onHost) {
        var keys = TestPushKeys.generate();
        var auth = new byte[16];
        new SecureRandom().nextBytes(auth);
        String path = "/phone/" + java.util.UUID.randomUUID();
        var phone = new Phone("https://" + onHost + path, keys, TestPushKeys.text(auth));
        phones.put(path, phone);
        return phone;
    }

    /** Forgets all phones and lets every held request go. */
    public void reset() {
        release.countDown();
        release = new CountDownLatch(1);
        phones.clear();
    }

    /** One phone's browser subscription, what reached it and how the service answers for it. */
    public final class Phone {
        public final String endpoint;
        public final String p256dh;
        public final String auth;
        private final PrivateKey privateKey;
        private final List<Message> received = new CopyOnWriteArrayList<>();
        private volatile int status = 201;
        private volatile Map<String, String> replyHeaders = Map.of();
        private volatile byte[] replyBody = new byte[0];
        private volatile boolean hangs;
        private volatile Consumer<Message> meanwhile = message -> {};

        private Phone(String endpoint, TestPushKeys keys, String auth) {
            this.endpoint = endpoint;
            this.p256dh = keys.publicKey();
            this.auth = auth;
            try {
                this.privateKey = KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(
                        new BigInteger(1, Base64.getUrlDecoder().decode(keys.privateKey())), P256.CURVE));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        }

        /** Every message that arrived, whatever was answered. */
        public List<Message> received() {
            return received;
        }

        public void answer(int status) {
            answer(status, Map.of());
        }

        public void answer(int status, Map<String, String> headers) {
            this.status = status;
            this.replyHeaders = headers;
        }

        public void answerWithBody(int status, int bytes) {
            this.status = status;
            this.replyBody = new byte[bytes];
        }

        /** Takes the message and gives no answer until {@link FakePushService#reset()}. */
        public void hang() {
            hangs = true;
        }

        /** Runs while the sender waits for the answer, with the message of that request. */
        public void meanwhile(Consumer<Message> action) {
            meanwhile = action;
        }

        /** The body of PUT /api/phone for this phone. */
        public String subscription() {
            return "{\"endpoint\":\"%s\",\"keys\":{\"p256dh\":\"%s\",\"auth\":\"%s\"}}"
                    .formatted(endpoint, p256dh, auth);
        }
    }

    private void take(HttpExchange exchange) throws IOException {
        var waiting = release;
        var phone = phones.get(exchange.getRequestURI().getPath());
        try (exchange) {
            byte[] body = exchange.getRequestBody().readAllBytes();
            if (phone == null) {
                exchange.sendResponseHeaders(410, -1);
                return;
            }
            var headers = new java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name, values.getFirst()));
            checkVapid(headers.get("Authorization"), phone.endpoint);
            var json = JsonMapper.builder().build().readTree(decrypt(phone, body));
            var message = new Message(
                    json.get("title").stringValue(),
                    json.has("body") ? json.get("body").stringValue() : null,
                    json.get("tag").stringValue(),
                    headers);
            phone.received.add(message);
            phone.meanwhile.accept(message);
            if (phone.hangs) {
                waiting.await(60, TimeUnit.SECONDS);
            }
            phone.replyHeaders.forEach(exchange.getResponseHeaders()::set);
            exchange.sendResponseHeaders(phone.status, phone.replyBody.length == 0 ? -1 : phone.replyBody.length);
            if (phone.replyBody.length > 0) {
                exchange.getResponseBody().write(phone.replyBody);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IOException("the fake could not read a notification", e);
        }
    }

    /** RFC 8292: a token for this service, signed with the key it names. */
    private static void checkVapid(String authorization, String endpoint) throws GeneralSecurityException {
        var parts = authorization.substring("vapid t=".length()).split(", k=");
        var token = parts[0].split("\\.");
        var signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initVerify(KeyFactory.getInstance("EC")
                .generatePublic(new ECPublicKeySpec(P256.point(parts[1]), P256.CURVE)));
        signature.update((token[0] + "." + token[1]).getBytes(StandardCharsets.US_ASCII));
        var claims = JsonMapper.builder().build().readTree(Base64.getUrlDecoder().decode(token[1]));
        if (!signature.verify(Base64.getUrlDecoder().decode(token[2]))
                || !endpoint.startsWith(claims.get("aud").stringValue() + "/")
                || !claims.has("exp") || !claims.has("sub")) {
            throw new IllegalStateException("not a VAPID token for this service");
        }
    }

    /** What the browser does with the body (RFC 8291), written apart from the sender's side. */
    private static byte[] decrypt(Phone phone, byte[] body) throws GeneralSecurityException {
        var in = ByteBuffer.wrap(body);
        var salt = new byte[16];
        in.get(salt);
        in.getInt(); // record size
        var senderKey = new byte[in.get() & 0xff];
        in.get(senderKey);
        var sealed = new byte[in.remaining()];
        in.get(sealed);

        var agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(phone.privateKey);
        agreement.doPhase(KeyFactory.getInstance("EC").generatePublic(
                new ECPublicKeySpec(P256.point(TestPushKeys.text(senderKey)), P256.CURVE)), true);
        var info = ByteBuffer.allocate(14 + 65 + 65 + 1);
        info.put("WebPush: info\0".getBytes(StandardCharsets.US_ASCII))
                .put(Base64.getUrlDecoder().decode(phone.p256dh)).put(senderKey).put((byte) 1);
        byte[] input = hmac(hmac(Base64.getUrlDecoder().decode(phone.auth), agreement.generateSecret()), info.array());
        byte[] key = hmac(salt, input);
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,
                new SecretKeySpec(Arrays.copyOf(hmac(key, "Content-Encoding: aes128gcm\0\1"
                        .getBytes(StandardCharsets.US_ASCII)), 16), "AES"),
                new GCMParameterSpec(128, Arrays.copyOf(hmac(key, "Content-Encoding: nonce\0\1"
                        .getBytes(StandardCharsets.US_ASCII)), 12)));
        byte[] plain = cipher.doFinal(sealed);
        if (plain[plain.length - 1] != 2) {
            throw new IllegalStateException("not the last record");
        }
        return Arrays.copyOf(plain, plain.length - 1);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    /** A new certificate for localhost and 127.0.0.1, made with the JDK's keytool and thrown away. */
    private static SSLContext selfSigned() throws IOException {
        Path folder = Files.createTempDirectory("fake-push");
        Path store = folder.resolve("fake.p12");
        char[] password = "changeit".toCharArray();
        try {
            var keytool = new ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                    "-genkeypair", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=localhost",
                    "-ext", "SAN=dns:localhost,ip:127.0.0.1", "-validity", "2", "-storetype", "PKCS12",
                    "-keystore", store.toString(), "-storepass", new String(password))
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (keytool.waitFor() != 0) {
                throw new IllegalStateException("keytool made no certificate");
            }
            var keys = KeyStore.getInstance(store.toFile(), password);
            var own = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            own.init(keys, password);
            var trusted = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trusted.init(keys);
            var context = SSLContext.getInstance("TLS");
            context.init(own.getKeyManagers(), trusted.getTrustManagers(), null);
            return context;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        } finally {
            Files.deleteIfExists(store);
            Files.delete(folder);
        }
    }
}
