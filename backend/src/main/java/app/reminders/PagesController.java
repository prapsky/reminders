package app.reminders;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** The page paths of the site: the React app reads the path and shows the page. Any other path is 404, see ApiErrorController. */
@Controller
class PagesController {
    @GetMapping({"/", "/sign-in", "/sign-up", "/forgot-password", "/reset-password",
        "/reminders/new", "/reminders/{id:[0-9]+}"})
    String page() {
        return "forward:/index.html";
    }
}
