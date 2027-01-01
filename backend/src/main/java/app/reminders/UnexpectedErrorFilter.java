package app.reminders;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import org.apache.catalina.connector.ClientAbortException;
import org.apache.coyote.CloseNowException;
import org.postgresql.util.PSQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Logs what nothing else handled, from a controller or a filter, once and in one line, and answers 500, or cuts the
 * response off when it has begun. A client that went away is no error. The line names classes and the database's
 * constraint only: a message may hold private values, and so may the request's address.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class UnexpectedErrorFilter extends OncePerRequestFilter {
    /** For a failure that Spring MVC would handle itself: the attribute that brings it here. */
    static final String FAILURE = UnexpectedErrorFilter.class.getName() + ".failure";

    private static final Logger log = LoggerFactory.getLogger(UnexpectedErrorFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            failed(request, response, e);
            return;
        }
        if (request.getAttribute(FAILURE) instanceof Exception e) {
            failed(request, response, e);
        }
    }

    private static void failed(HttpServletRequest request, HttpServletResponse response, Exception e)
            throws IOException {
        // Tomcat's own type for the connection to the client. A "broken pipe" to the database is not one.
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ClientAbortException) {
                return;
            }
        }
        // null when it failed before a controller was chosen
        Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        log.error("Request failed: {} {}: {}", request.getMethod(), route == null ? "(no route)" : route, kinds(e));
        if (response.isCommitted()) {
            // Tomcat drops the connection without ending the response, and logs this only at debug level
            throw new CloseNowException();
        }
        response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    }

    /** The class of each cause, and the line of our own code nearest to the first of them. */
    private static String kinds(Throwable error) {
        var kinds = new ArrayList<String>();
        String at = "";
        for (Throwable e = error; e != null; e = e.getCause()) {
            String kind = e.getClass().getSimpleName();
            if (e instanceof SQLException sql) {
                kind += " " + sql.getSQLState();
            }
            if (e instanceof PSQLException sql && sql.getServerErrorMessage() != null
                    && sql.getServerErrorMessage().getConstraint() != null) {
                kind += " " + sql.getServerErrorMessage().getConstraint();
            }
            kinds.add(kind);
            at = Arrays.stream(e.getStackTrace())
                    .filter(frame -> frame.getClassName().startsWith("app.reminders.")
                            && !frame.getClassName().equals(UnexpectedErrorFilter.class.getName()))
                    .findFirst()
                    .map(frame -> " at " + frame)
                    .orElse(at);
        }
        return String.join(" > ", kinds) + at;
    }
}
