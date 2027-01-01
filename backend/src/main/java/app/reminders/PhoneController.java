package app.reminders;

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

    private final PushSettings settings;
    private final PhoneUseCase phones;

    PhoneController(PushSettings settings, PhoneUseCase phones) {
        this.settings = settings;
        this.phones = phones;
    }

    /** Remembers the browser of this session, to be notified while the session lasts. */
    @PutMapping("/api/phone")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user,
            @RequestBody PhoneRequest body,
            HttpServletRequest request) {
        var phone = body.toInput(settings.allowedHosts());
        phones.save(request.getSession().getId(), phone);
    }

    /** What the browser takes as applicationServerKey when it subscribes. */
    @GetMapping("/api/push-key")
    PushKey pushKey(@AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user) {
        return new PushKey(settings.publicKey());
    }
}
