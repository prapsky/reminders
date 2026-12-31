package app.reminders;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The one place that turns a status into the contract's error body. Spring MVC, Spring Security, the firewall,
 * our filters and unhandled exceptions all end here through the servlet error dispatch.
 */
@RestController
class ApiErrorController implements ErrorController {
    record ErrorBody(String error, Map<String, String> fields) {}

    @RequestMapping("/error")
    ResponseEntity<ErrorBody> error(HttpServletRequest request) {
        // no status attribute: someone asked for /error itself
        int status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer s ? s : 404;
        String code = switch (status) {
            case 401 -> "signed_out";
            case 403 -> "forbidden";
            case 404 -> "not_found";
            case 413 -> "too_large";
            default -> status < 500 ? "invalid_input" : "server_error";
        };
        // the type is set so that the Accept header cannot turn the reply into something else
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ErrorBody(code, Map.of()));
    }
}
