package app.reminders.adapter.web.reminder;

import app.reminders.adapter.web.error.ApiException;
import app.reminders.adapter.web.security.CurrentUser;
import app.reminders.application.reminder.ListRemindersUseCase;
import app.reminders.application.reminder.Paging;
import app.reminders.application.reminder.ReminderUseCase;
import app.reminders.domain.Refusal;
import app.reminders.domain.reminder.Reminder;
import app.reminders.domain.reminder.ReminderInput;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReminderController {
    record ListRequest(String limit, String offset) {
        ListRemindersUseCase.Input toInput(long userId) {
            var fields = new LinkedHashMap<String, String>();
            if (sent(limit) && !(isWholeNumber(limit) && inLimitRange(Integer.parseInt(limit)))) {
                fields.put("limit", "not_valid");
            }
            if (sent(offset) && !isWholeNumber(offset)) {
                fields.put("offset", "not_valid");
            }
            if (!fields.isEmpty()) {
                throw ApiException.invalid(fields);
            }
            return new ListRemindersUseCase.Input(userId, number(limit), number(offset));
        }

        private static boolean sent(String text) {
            return text != null && !text.isEmpty();
        }

        private static Integer number(String text) {
            return sent(text) ? Integer.valueOf(text) : null;
        }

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

    private final ListRemindersUseCase lists;
    private final ReminderUseCase reminders;
    private final Clock clock;

    ReminderController(ListRemindersUseCase lists, ReminderUseCase reminders, Clock clock) {
        this.lists = lists;
        this.reminders = reminders;
        this.clock = clock;
    }

    @PostMapping("/api/reminders")
    @ResponseStatus(HttpStatus.CREATED)
    ReminderResponse create(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user,
            @RequestBody CreateReminderRequest body) {
        var input = body.toInput(clock.instant());
        return ReminderResponse.from(reminders.create(user.id(), input.reminder(), input.requestId()));
    }

    @GetMapping("/api/reminders")
    ListResponse list(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset) {
        var page = lists.list(new ListRequest(limit, offset).toInput(user.id()));
        return new ListResponse(
                page.items().stream().map(ReminderResponse::from).toList(),
                new Meta(page.total(), page.limit(), page.offset()));
    }

    @GetMapping("/api/reminders/{id}")
    ReminderResponse get(@AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user, @PathVariable String id) {
        return ReminderResponse.from(reminders.get(user.id(), reminderId(id)));
    }

    @PutMapping("/api/reminders/{id}")
    ReminderResponse change(
            @AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user,
            @PathVariable String id,
            @RequestBody ReminderRequest body) {
        ReminderInput input = body.toInput(clock.instant());
        return ReminderResponse.from(reminders.change(user.id(), reminderId(id), input));
    }

    @DeleteMapping("/api/reminders/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal(errorOnInvalidType = true) CurrentUser user, @PathVariable String id) {
        reminders.delete(user.id(), reminderId(id));
    }

    private static long reminderId(String text) {
        try {
            long id = Long.parseLong(text);
            if (id > 0 && text.charAt(0) != '+') {
                return id;
            }
        } catch (NumberFormatException notAnId) {
        }
        throw new Refusal.NotFound();
    }
}
