# 26: send-due-reminders

Status: ready-for-agent
Worker: backend
Blocked by: 16, 25
Requirements: FR-5.1, FR-5.4, G-4
Scenarios: The notification is sent on time, once; No notification before the due time; A reminder without a description; The user is signed in on two phones; Two reminders are due at the same time; The due time follows the user's time zone; A reminder keeps the same moment after the user changes time zone
Folders: backend/
Tests: the sender with a settable clock, a fake push service and real PostgreSQL

The sender from PLAN.md decisions 6 and 7: claims with SKIP LOCKED, many sends at once, retries, removes phones the push service calls gone, encrypts per RFC 8291.

Done when:
- [ ] The server sends each due reminder within 1 minute, once to each allowed phone, also after a time zone change
- [ ] Two senders at once still send once
- [ ] A restart in the middle misses nothing
- [ ] Reminders that came due while the server was down are sent when it is back
