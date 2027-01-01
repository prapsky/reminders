package app.reminders.adapter.web.security;

import java.io.Serializable;
import java.security.Principal;

/** A stored session without a password version deserializes as 0, every account's version until its first reset. */
public record CurrentUser(long id, int passwordVersion) implements Principal, Serializable {
    /** Spring Session stores this as principal_name, by which all sessions of one user are found. */
    @Override
    public String getName() {
        return String.valueOf(id);
    }
}
