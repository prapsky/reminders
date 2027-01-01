package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.Sender;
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
import java.util.Locale;
import java.util.regex.Pattern;

/** What reaches the phones, and when. */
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

    /** Due then: nothing a second before, one message at that moment. */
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

    private Instant featureTime(String time) {
        return LocalDateTime.parse(time, ClockSteps.TIME).atZone(phones.zone()).toInstant();
    }
}
