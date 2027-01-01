package app.reminders;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;

/** The one place that signs a user in: a new session, then the user into it. */
@Component
class SignIn {
    private final HttpSessionSecurityContextRepository sessions = new HttpSessionSecurityContextRepository();

    void signIn(long userId, int passwordVersion, HttpServletRequest request, HttpServletResponse response) {
        // a new session, not only a new id: an id planted before sign-in is worth nothing, and what
        // is tied to the old session (a phone) ends with it instead of passing to this user
        var old = request.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        request.getSession();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(new CurrentUser(userId, passwordVersion), null, List.of()));
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, request, response);
    }
}
