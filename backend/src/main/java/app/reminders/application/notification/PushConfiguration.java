package app.reminders.application.notification;

import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;

/** What the web and the push code need of the push settings. */
public interface PushConfiguration {
    String publicKey();

    /** Who a push service may write to about this server. */
    String subject();

    PrivateKey signingKey() throws GeneralSecurityException;

    /** Whether the server may call this endpoint. */
    boolean allows(String address);

    /** An entry naming host and port is a push service of our own, such as a fake on this computer. */
    boolean isOwnService(URI address);
}
