package app.reminders;

import java.io.Serializable;
import java.security.Principal;

/**
 * What the session knows about the signed-in user. A session from before there were password versions reads as
 * version 0, which is every account's until its first reset.
 */
record CurrentUser(long id, int passwordVersion) implements Principal, Serializable {
    /** Stored with the session (principal_name), so that all sessions of one user can be found and ended. */
    @Override
    public String getName() {
        return String.valueOf(id);
    }
}
