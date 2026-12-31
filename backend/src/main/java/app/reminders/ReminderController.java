package app.reminders;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReminderController {
    /** The query parameters as text, so that every invalid one is named. null or empty = not sent. */
    record ListQuery(String limit, String offset) {
        /** Field to field code, for every invalid field. */
        Map<String, String> invalidFields() {
            var fields = new LinkedHashMap<String, String>();
            if (sent(limit) && !(isWholeNumber(limit) && inLimitRange(Integer.parseInt(limit)))) {
                fields.put("limit", "not_valid");
            }
            if (sent(offset) && !isWholeNumber(offset)) {
                fields.put("offset", "not_valid");
            }
            return fields;
        }

        /** Only when nothing is invalid. */
        Paging paging() {
            return Paging.of(
                    sent(limit) ? Integer.valueOf(limit) : null, sent(offset) ? Integer.valueOf(offset) : null);
        }

        private static boolean sent(String text) {
            return text != null && !text.isEmpty();
        }

        /** 0 or more, and small enough for an int. */
        private static boolean isWholeNumber(String text) {
            return text.matches("\\d{1,9}");
        }

        private static boolean inLimitRange(int limit) {
            return limit >= 1 && limit <= Paging.MAX_LIMIT;
        }
    }

    record ReminderResponse(long id, String title, String description, Instant dueAt) {
        static ReminderResponse from(Reminder r) {
            return new ReminderResponse(r.id(), r.title(), r.description(), r.dueAt());
        }
    }

    record Meta(long total, int limit, int offset) {}

    record ListResponse(List<ReminderResponse> data, Meta meta) {}

    private final ReminderListService reminders;
    private final ReminderRepository repository;
    private final Clock clock;

    ReminderController(ReminderListService reminders, ReminderRepository repository, Clock clock) {
        this.reminders = reminders;
        this.repository = repository;
        this.clock = clock;
    }

    /** One write and no rule beyond the field checks, so there is no service in between. */
    @PostMapping("/api/reminders")
    @ResponseStatus(HttpStatus.CREATED)
    ReminderResponse create(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user, @RequestBody ReminderRequest body) {
        return ReminderResponse.from(repository.create(user.id(), body.toInput(clock.instant())));
    }

    @GetMapping("/api/reminders")
    ListResponse list(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset) {
        var query = new ListQuery(limit, offset);
        var fields = query.invalidFields();
        if (!fields.isEmpty()) {
            throw ApiException.invalid(fields);
        }
        var page = reminders.list(user.id(), query.paging());
        return new ListResponse(
                page.items().stream().map(ReminderResponse::from).toList(),
                new Meta(page.total(), page.paging().limit(), page.paging().offset()));
    }
}
