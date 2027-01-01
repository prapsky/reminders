package app.reminders.adapter.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class PagesController {
    @GetMapping({"/", "/sign-in", "/sign-up", "/forgot-password", "/reset-password",
        "/reminders/new", "/reminders/{id:[0-9]+}"})
    String page() {
        return "forward:/index.html";
    }
}
