-- A sign-in that looked at the password before its account was deleted stores its session afterwards. The session is
-- removed again as its transaction commits; until then the lock makes a deletion under way and this one take turns.
-- principal_name is the user's id (CurrentUser).
CREATE FUNCTION end_session_of_deleted_user() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM users WHERE id = NEW.principal_name::bigint FOR KEY SHARE;
    IF NOT FOUND THEN
        DELETE FROM spring_session WHERE primary_id = NEW.primary_id;
    END IF;
    RETURN NULL;
END $$;

-- deferred: at commit the session's attributes are written too, and go with it
CREATE CONSTRAINT TRIGGER spring_session_user_exists
    AFTER INSERT ON spring_session DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW WHEN (NEW.principal_name IS NOT NULL) EXECUTE FUNCTION end_session_of_deleted_user();
