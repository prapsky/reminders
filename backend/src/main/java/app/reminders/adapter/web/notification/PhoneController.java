package app.reminders.adapter.web.notification;

import app.reminders.adapter.web.security.CurrentUser;
import app.reminders.application.notification.PhoneUseCase;
import app.reminders.application.notification.PushConfiguration;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PhoneController {
    record PushKey(String publicKey) {}

    private final PushConfiguration settings;
    private final PhoneUseCase phones;

    PhoneController(PushConfiguration settings, PhoneUseCase phones) {
        this.settings = settings;
        this.phones = phones;
    }

    @PutMapping("/api/phone")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user,
            @RequestBody PhoneRequest body,
            HttpServletRequest request) {
        var phone = body.toInput(settings);
        phones.save(request.getSession().getId(), phone);
    }

    @GetMapping("/api/push-key")
    PushKey pushKey(@AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user) {
        return new PushKey(settings.publicKey());
    }
}
