# 41: review-fixes-backend

Status: resolved
Worker: backend
Blocked by: 38
Requirements: FR-1, FR-6
Scenarios: None
Folders: backend/
Tests: the API on real PostgreSQL; query tests; the sender tests

Fixes from the code review.

Done when:
- [x] `POST /api/reminders` takes the optional `requestId` of CONTRACT.md: the same one again from the same user, also at the same moment, leaves one reminder with the last sent fields; another user's has no effect; without one nothing changes. New migration V9; existing reminders stay as they are
- [x] An email with outer no-break or other Unicode spaces is accepted, stripped the way reminder text is, with one shared function
- [x] A phone address with `:443` counts as the same push host as the one without, and a host whose count is back at 0 is not kept in memory
- [x] The public key is returned without a service method that only passes a setting on
- [x] The whole backend suite passes
