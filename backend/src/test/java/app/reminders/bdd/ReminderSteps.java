package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reminders, created by a request from the person's own phone. */
public class ReminderSteps {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US);
    private static final DateTimeFormatter CLOCK_TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private final Phones phones;
    private final JdbcClient db;
    private int status; // of the last create request
    private Saved sent; // and what it should have stored
    private Map<String, String> before; // the stored fields of the reminder a change was sent for
    private String changedField; // and the field it gave a new value

    public ReminderSteps(Phones phones, JdbcClient db) {
        this.phones = phones;
        this.db = db;
    }

    @Given("{word} has these reminders, created in this order:")
    public void hasTheseReminders(String name, List<Map<String, String>> reminders) {
        reminders.forEach(r -> hasAReminderFor(name, r.get("title"), r.get("due")));
    }

    @Given("{word} has a reminder {string} for {string}")
    public void hasAReminderFor(String name, String title, String due) {
        createsAReminder(name, title, due);
        assertThat(status).isEqualTo(201);
    }

    @Given("{word} has a reminder {string} with description {string} for {string}")
    public void hasADescribedReminder(String name, String title, String description, String due) {
        var parts = due.split(" ");
        create(name, title, description, parts[0], parts[1]);
        assertThat(status).isEqualTo(201);
    }

    @Given("another user {string} has a reminder {string}")
    public void anotherUserHasAReminder(String name, String title) {
        var site = phones.open(name, phones.zone());
        var account = Map.of("email", name.toLowerCase(Locale.ROOT) + "@example.com", "password", "abcd1234");
        assertThat(AccountSteps.api(site, "POST", "/api/account", account).status()).isEqualTo(201);
        hasAReminderFor(name, title, "2027-01-11 09:00");
    }

    @Given("{word} has no reminders")
    public void hasNoReminders(String name) {
        assertThat(db.sql("SELECT count(*) FROM reminders JOIN users u ON u.id = user_id WHERE u.email = ?")
                .param(name.toLowerCase(Locale.ROOT) + "@example.com")
                .query(Long.class).single()).isZero();
    }

    @When("{word} opens the list")
    public void opensTheList(String name) {
        phones.of(name).navigate("/");
    }

    @Then("the list shows, in this order:")
    public void theListShowsInThisOrder(List<Map<String, String>> expected) {
        var rows = phones.of("Ani").getByRole(AriaRole.LISTITEM);
        assertThat(rows).hasCount(expected.size());
        for (int i = 0; i < expected.size(); i++) {
            var due = LocalDateTime.parse(expected.get(i).get("due"), ClockSteps.TIME);
            assertThat(rows.nth(i).getByRole(AriaRole.HEADING)).hasText(expected.get(i).get("title"));
            // as an en-US phone writes it; the comma or "at" between day and time is the browser's choice
            assertThat(rows.nth(i).locator("time")).hasText(Pattern.compile("^" + DAY.format(due) + "\\D+"
                    + CLOCK_TIME.format(due).replace(" ", "\\s") + "$"));
        }
    }

    @Then("{string} is not shown")
    public void isNotShown(String title) {
        var site = phones.of("Ani");
        // only once the list is there does an absent title mean anything
        assertThat(site.getByText("You have no reminders yet.")).isVisible();
        assertThat(site.getByText(title)).hasCount(0);
        assertThat(db.sql("SELECT title FROM reminders").query(String.class).list()).contains(title);
    }

    @Then("{word} sees a short message and a way to create a reminder")
    public void seesAShortMessageAndAWayToCreate(String name) {
        var site = phones.of(name);
        assertThat(site.getByText("You have no reminders yet.")).isVisible();
        var create = site.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("New reminder"));
        assertThat(create).isVisible();
        create.click(); // the page behind it is ticket 17
        assertThat(site).hasURL(Pattern.compile("/reminders/new$"));
    }

    @Then("{string} is shown and marked as past")
    public void isShownAndMarkedAsPast(String title) {
        var row = row(phones.of("Ani"), title);
        assertThat(row).isVisible();
        assertThat(row.getByText("Past", new Locator.GetByTextOptions().setExact(true))).isVisible();
    }

    @Then("{string} appears in {word}'s list")
    public void appearsInTheList(String title, String name) {
        assertThat(row(phones.of(name), title)).isVisible();
    }

    private static Locator row(Page site, String title) {
        return site.getByRole(AriaRole.LISTITEM).filter(new Locator.FilterOptions()
                .setHas(site.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(title).setExact(true))));
    }

    @When("a create request is sent for {word} with the date {string}")
    public void aCreateRequestIsSentWithTheDate(String name, String date) {
        post(phones.of(name), "Pay rent", null, date, "09:00");
    }

    @When("{word} creates a reminder {string} for {string}")
    public void createsAReminder(String name, String title, String due) {
        var parts = due.split(" ");
        create(name, title, null, parts[0], parts[1]);
    }

    @When("{word} creates a reminder with a title of {int} characters")
    public void createsAReminderWithATitleOf(String name, int length) {
        create(name, "a".repeat(length), null, "2027-01-11", "09:00");
    }

    @When("{word} creates a reminder with a description of {int} characters")
    public void createsAReminderWithADescriptionOf(String name, int length) {
        create(name, "Pay rent", "a".repeat(length), "2027-01-11", "09:00");
    }

    @Then("the request is rejected")
    public void theRequestIsRejected() {
        assertThat(status).isEqualTo(400);
    }

    @Then("no reminder is saved")
    public void noReminderIsSaved() {
        assertThat(saved()).isEmpty();
    }

    @Then("the reminder is saved")
    public void theReminderIsSaved() {
        assertThat(status).isEqualTo(201);
        assertThat(saved()).containsExactly(sent);
    }

    @Then("the result is {string}")
    public void theResultIs(String result) {
        switch (result) {
            case "saved" -> theReminderIsSaved();
            case "not saved" -> {
                theRequestIsRejected();
                noReminderIsSaved();
            }
            default -> throw new IllegalArgumentException(result);
        }
    }

    @When("{word} changes the {word} of {string} to {string} and saves")
    public void changesOneField(String name, String field, String title, String value) {
        long id = db.sql("SELECT id FROM reminders WHERE title = ?").param(title).query(Long.class).single();
        before = fields(id);
        changedField = field;
        var change = new HashMap<>(before);
        assertThat(change.put(field, value)).as("a field of a reminder: %s", field).isNotNull();
        change.remove("id");
        change.remove("owner");
        var site = phones.of(name);
        change.put("timeZone", zoneOf(site));
        status = AccountSteps.api(site, "PUT", "/api/reminders/" + id, change).status();
    }

    @Then("the {word} is saved as {string}")
    public void theFieldIsSavedAs(String field, String value) {
        assertThat(status).isEqualTo(200);
        assertThat(fields(Long.parseLong(before.get("id")))).containsEntry(field, value);
    }

    @Then("the other fields stay the same")
    public void theOtherFieldsStayTheSame() {
        var after = fields(Long.parseLong(before.get("id")));
        var expected = new LinkedHashMap<>(before);
        expected.put(changedField, after.get(changedField));
        assertThat(after).isEqualTo(expected);
    }

    @Then("the change is not saved")
    public void theChangeIsNotSaved() {
        assertThat(status).isEqualTo(400);
    }

    @Then("{string} keeps its old values")
    public void keepsItsOldValues(String title) {
        var after = fields(Long.parseLong(before.get("id")));
        assertThat(after).isEqualTo(before).containsEntry("title", title);
    }

    /** A stored reminder, its moment as the date and time the phone's time zone gives it. */
    private Map<String, String> fields(long id) {
        return db.sql("SELECT user_id, title, description, due_at FROM reminders WHERE id = ?")
                .param(id)
                .query((rs, row) -> {
                    var due = rs.getObject("due_at", OffsetDateTime.class).atZoneSameInstant(phones.zone());
                    Map<String, String> fields = new LinkedHashMap<>();
                    fields.put("id", String.valueOf(id));
                    fields.put("owner", rs.getString("user_id"));
                    fields.put("title", rs.getString("title"));
                    fields.put("description", rs.getString("description"));
                    fields.put("date", due.toLocalDate().toString());
                    fields.put("time", due.toLocalTime().toString());
                    return fields;
                })
                .single();
    }

    private static String zoneOf(Page site) {
        return (String) site.evaluate("Intl.DateTimeFormat().resolvedOptions().timeZone");
    }

    private void create(String name, String title, String description, String date, String time) {
        sent = new Saved(title, description,
                LocalDateTime.parse(date + "T" + time).atZone(phones.zone()).toInstant());
        post(phones.of(name), title, description, date, time);
    }

    private void post(Page site, String title, String description, String date, String time) {
        var body = new HashMap<String, String>();
        body.put("title", title);
        body.put("description", description);
        body.put("date", date);
        body.put("time", time);
        body.put("timeZone", zoneOf(site));
        status = AccountSteps.api(site, "POST", "/api/reminders", body).status();
    }

    private List<Saved> saved() {
        return db.sql("SELECT title, description, due_at FROM reminders")
                .query((rs, row) -> new Saved(
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getObject("due_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    private record Saved(String title, String description, Instant dueAt) {}
}
