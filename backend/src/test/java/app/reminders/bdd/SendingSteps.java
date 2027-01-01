package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.support.FakePushService;
import app.reminders.application.notification.Sender;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class SendingSteps {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US);
    private static final DateTimeFormatter CLOCK_TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private final Phones phones;
    private final Sender sender;

    public SendingSteps(Phones phones, Sender sender) {
        this.phones = phones;
        this.sender = sender;
    }

    @Then("exactly {int} notification has been sent for {string}")
    public void exactlySoManyHaveBeenSent(int count, String title) {
        assertThat(phones.arrivals(title)).hasSize(count);
    }

    @Then("no notification has been sent for {string}")
    public void noneHasBeenSent(String title) {
        assertThat(phones.pushPhones()).as("phones that could have been sent one").isNotEmpty();
        assertThat(phones.arrivals(title)).isEmpty();
    }

    @Then("it was sent between {string} and {string}")
    public void itWasSentBetween(String from, String to) {
        assertThat(phones.arrivals("Pay rent")).singleElement()
                .satisfies(a -> assertThat(a.at()).isBetween(featureTime(from), featureTime(to)));
    }

    @Then("it shows the title {string} and the description {string}")
    public void itShows(String title, String description) {
        assertThat(phones.arrivals(title)).singleElement()
                .satisfies(a -> assertThat(a.message().body()).isEqualTo(description));
    }

    @Then("the notification for {string} shows only the title")
    public void showsOnlyTheTitle(String title) {
        assertThat(phones.arrivals(title)).singleElement()
                .satisfies(a -> assertThat(a.message().body()).isNull());
    }

    @Then("each phone has been sent exactly {int} notification for {string}")
    public void eachPhoneHasBeenSent(int count, String title) {
        assertThat(phones.pushPhones()).hasSize(2).allSatisfy(phone -> assertThat(phone.received())
                .filteredOn(m -> m.title().equals(title)).hasSize(count));
    }

    @Then("the notification for {string} is due at {string} UTC")
    public void isDueAt(String title, String time) {
        var due = LocalDateTime.parse(time, ClockSteps.TIME).toInstant(ZoneOffset.UTC);
        phones.connect();
        phones.setTime(due.minusSeconds(1));
        sender.sendDue();
        assertThat(phones.arrivals(title)).isEmpty();
        phones.setTime(due);
        sender.sendDue();
        assertThat(phones.arrivals(title)).hasSize(1);
    }

    @Then("the notification for {string} is still due at {string} UTC")
    public void isStillDueAt(String title, String time) {
        isDueAt(title, time);
    }

    @Given("{word}'s phone has moved to time zone {string}")
    public void hasMovedTo(String name, String zone) {
        phones.move(name, ZoneId.of(zone));
    }

    /** The time as the list on that phone writes it; the comma or "at" between day and time is the browser's choice. */
    @Then("{string} is shown as due at {string}")
    public void isShownAsDueAt(String title, String time) {
        var site = phones.latest();
        var due = LocalDateTime.parse(time, ClockSteps.TIME);
        var row = site.getByRole(AriaRole.LISTITEM).filter(new Locator.FilterOptions()
                .setHas(site.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(title).setExact(true))));
        assertThat(row.locator("time")).hasText(Pattern.compile(
                "^" + DAY.format(due) + "\\D+" + CLOCK_TIME.format(due).replace(" ", "\\s") + "$"));
    }

    private List<Phones.Arrival> arrivedBeforeChange = List.of();

    @Given("{string} has already sent its notification")
    public void hasAlreadySent(String title) {
        phones.connect();
        sender.sendDue();
        arrivedBeforeChange = phones.arrivals(title);
        assertThat(arrivedBeforeChange).hasSize(1);
    }

    @Then("{int} new notification has been sent for {string}")
    public void soManyNewHaveBeenSent(int count, String title) {
        var all = phones.arrivals(title);
        assertThat(all).hasSize(arrivedBeforeChange.size() + count);
        assertThat(all.subList(arrivedBeforeChange.size(), all.size())).allSatisfy(a -> {
            assertThat(a.at()).isEqualTo(phones.now());
            assertThat(arrivedBeforeChange).noneMatch(e -> e.message().tag().equals(a.message().tag()));
        });
    }

    @Then("the first phone has been sent no notification for {string}")
    public void theFirstPhoneHasBeenSentNone(String title) {
        assertThat(phones.pushPhones()).hasSize(2);
        assertThat(received(0, title)).isEmpty();
    }

    @Then("the second phone has been sent exactly {int} notification for {string}")
    public void theSecondPhoneHasBeenSent(int count, String title) {
        assertThat(received(1, title)).hasSize(count);
    }

    @Then("that phone has been sent no notification for {string}")
    public void thatPhoneHasBeenSentNone(String title) {
        assertThat(phones.pushPhones()).hasSize(1);
        assertThat(received(0, title)).isEmpty();
    }

    private List<FakePushService.Message> received(int phone, String title) {
        return phones.pushPhones().get(phone).received().stream().filter(m -> m.title().equals(title)).toList();
    }

    private Instant featureTime(String time) {
        return LocalDateTime.parse(time, ClockSteps.TIME).atZone(phones.zone()).toInstant();
    }
}
