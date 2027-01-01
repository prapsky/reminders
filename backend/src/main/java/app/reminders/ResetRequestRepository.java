package app.reminders;

import java.time.Instant;

interface ResetRequestRepository {
    /** Until the transaction ends, no other one counts a request of this address. */
    void lock(String address);

    /** False = the address is at the limit, and the request is not counted. */
    boolean count(String address, Instant now, Instant expiresAt, int limit);

    void deleteExpired(Instant now);
}
