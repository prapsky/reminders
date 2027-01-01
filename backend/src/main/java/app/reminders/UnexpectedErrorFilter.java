package app.reminders;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import org.postgresql.util.PSQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Logs what nothing else handled, from a controller or a filter, once and in one line, and answers 500. It names
 * classes and the database's constraint only: a message may hold private values, and so may the request's address.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class UnexpectedErrorFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(UnexpectedErrorFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            // null when it failed before a controller was chosen
            Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            log.error("Request failed: {} {}: {}", request.getMethod(), route == null ? "(no route)" : route, kinds(e));
            if (!response.isCommitted()) {
                response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
        }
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
