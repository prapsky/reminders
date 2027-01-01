# 27: stop-old-notifications

Status: resolved
Worker: backend
Blocked by: 18, 20, 26
Requirements: FR-2.3, FR-2.5, FR-3.2, FR-6.13
Scenarios: Changing the time moves the notification; A past reminder notifies again after it gets a future time; A deleted reminder never notifies; Signing out on one phone stops notifications on that phone only; Two users share one phone
Folders: backend/
Tests: the sender with a settable clock, a fake push service and real PostgreSQL

Check just before sending that the reminder, its moment and the phone's session still hold.

A delivery waiting for another attempt after its reminder got a new time must not be sent at the old moment. A 401 or 403 from a push service is tried again, like an outage: our key or contact is wrong, not the phone.

Done when:
- [x] No notification comes for an old time, a deleted reminder or a signed-out phone
