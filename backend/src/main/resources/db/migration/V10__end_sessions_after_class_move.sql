-- A session stores the signed-in user under its class name, which has changed: an old one cannot be read and would give
-- a 500. All sessions end once, and with them their phones, until the next sign-in.
DELETE FROM spring_session;
