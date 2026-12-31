package app.reminders.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Page;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reminders, created by a request from the person's own phone. */
public class ReminderSteps {
    private final Phones phones;
    private final JdbcClient db;
    private int status; // of the last create request
    private Saved sent; // and what it should have stored

    public ReminderSteps(Phones phones, JdbcClient db) {
        this.phones = phones;
        this.db = db;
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
        body.put("timeZone", (String) site.evaluate("Intl.DateTimeFormat().resolvedOptions().timeZone"));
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
