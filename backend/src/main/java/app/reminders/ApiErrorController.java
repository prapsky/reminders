package app.reminders;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.util.UriUtils;

/**
 * The one place that turns a status into the contract's error body. Spring MVC, Spring Security, the firewall,
 * our filters and unhandled exceptions all end here through the servlet error dispatch.
 */
@RestController
@RestControllerAdvice
class ApiErrorController implements ErrorController {
    record ErrorBody(String error, Map<String, String> fields) {}

    private static final String REFUSAL = ApiErrorController.class.getName() + ".refusal";

    /** Keeps the code and the fields for the error dispatch below. */
    @ExceptionHandler
    void refused(ApiException e, HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setAttribute(REFUSAL, e);
        if (e.retryAfter != null) {
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfter));
        }
        response.sendError(e.status.value());
    }

    /** The one place that gives a service's refusal its code. */
    @ExceptionHandler
    void refusedByService(Refusal e, HttpServletRequest request, HttpServletResponse response) throws IOException {
        ApiException as = switch (e) {
            // also for what belongs to someone else
            case Refusal.NotFound _ -> new ApiException(HttpStatus.NOT_FOUND, "not_found");
            case Refusal.EmailTaken _ -> new ApiException(HttpStatus.CONFLICT, "email_taken");
            case Refusal.WrongCredentials _ -> new ApiException(HttpStatus.UNAUTHORIZED, "wrong_credentials");
            case Refusal.SessionEnded _ -> new ApiException(HttpStatus.UNAUTHORIZED, "signed_out");
            case Refusal.LinkNotValid _ -> new ApiException(HttpStatus.BAD_REQUEST, "link_not_valid");
            case Refusal.TooManyAttempts r -> {
                var refusal = new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts");
                refusal.retryAfter = r.wait.plusNanos(999_999_999).toSeconds(); // rounded up
                yield refusal;
            }
        };
        refused(as, request, response);
    }

    /** A body that cannot be read. Spring would log the parser's message, which quotes the body, password and all. */
    @ExceptionHandler
    void unreadable(HttpMessageNotReadableException e, HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_BAD_REQUEST);
    }

    /**
     * A reply that cannot be written. Spring would log the writer's message, and would end a response that has begun
     * as if it were complete.
     */
    @ExceptionHandler
    void unwritable(HttpMessageNotWritableException e, HttpServletRequest request, HttpServletResponse response) {
        request.setAttribute(UnexpectedErrorFilter.FAILURE, e);
    }

    @RequestMapping("/error")
    ResponseEntity<ErrorBody> error(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (response.isCommitted()) {
            return null; // the response was cut off: Tomcat asks for an error page to add to it, then closes
        }
        // no status attribute: someone asked for /error itself
        int status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer s ? s : 404;
        ApiException refusal = (ApiException) request.getAttribute(REFUSAL);
        if (status == 404 && refusal == null && opensAPage(request)) {
            // the site, which shows "Page not found"; the status stays 404
            response.setStatus(status); // not set yet when someone asks for /error itself
            request.getRequestDispatcher("/index.html").forward(request, response);
            return null;
        }
        String code = refusal != null ? refusal.code : switch (status) {
            case 401 -> "signed_out";
            case 403 -> "forbidden";
            case 404 -> "not_found";
            case 413 -> "too_large";
            default -> status < 500 ? "invalid_input" : "server_error";
        };
        // the type is set so that the Accept header cannot turn the reply into something else
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ErrorBody(code, refusal != null ? refusal.fields : Map.of()));
    }

    /** A browser opening an address outside /api. A name with a dot is a file, and a missing file stays missing. */
    private static boolean opensAPage(HttpServletRequest request) {
        // both attributes are absent when someone asks for /error itself
        String method = Objects.requireNonNullElse(
                (String) request.getAttribute(RequestDispatcher.ERROR_METHOD), request.getMethod());
        String path = UriUtils.decode(Objects.requireNonNullElse(
                (String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI), request.getRequestURI()),
                StandardCharsets.UTF_8);
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return HttpMethod.GET.matches(method)
                && accept != null && accept.contains(MediaType.TEXT_HTML_VALUE)
                && !path.equals("/api") && !path.startsWith("/api/")
                && path.lastIndexOf('.') < path.lastIndexOf('/');
    }
}
