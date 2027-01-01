package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Reminders. What a person does (When) goes through the form on their phone; what a scenario starts with (Given) is a
 * request from that phone, which is faster.
 */
public class ReminderSteps {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US);
    private static final DateTimeFormatter CLOCK_TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private final Phones phones;
    private final JdbcClient db;
    private int status; // of the last create request
    private Saved sent; // and what it should have stored
    private List<Saved> earlier = List.of(); // and what was stored before the form was sent
    private Map<String, String> before; // the stored fields of the reminder a change was sent for
    private String changedField; // and the field it gave a new value
    private Map<String, String> typed; // label to text, as last put into the form
    private boolean savingBroken;
    private long twin; // the second of two equal reminders, the one that gets deleted
    private int refusal; // the status that should have refused the last request
    private List<Map<String, Object>> stored; // every reminder row before that request

    public ReminderSteps(Phones phones, JdbcClient db) {
        this.phones = phones;
        this.db = db;
    }

    @Given("{word} has these reminders, created in this order:")
    public void hasTheseReminders(String name, List<Map<String, String>> reminders) {
        reminders.forEach(r -> hasAReminderFor(name, r.get("title"), r.get("due")));
    }

    @Given("{word} has a reminder {string} for {string}")
    @Given("{word} has a reminder {string} without a description for {string}")
    public void hasAReminderFor(String name, String title, String due) {
        var parts = due.split(" ");
        create(name, title, null, parts[0], parts[1]);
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

    @When("{word} creates a reminder:")
    public void createsAReminderWithFields(String name, Map<String, String> r) {
        submitNew(name, r.get("title"), r.get("description"), r.get("date"), r.get("time"));
    }

    @When("{word} creates a reminder {string} for {string}")
    public void createsAReminder(String name, String title, String due) {
        var parts = due.split(" ");
        submitNew(name, title, null, parts[0], parts[1]);
    }

    @When("{word} creates a reminder {string} for {string} without a description")
    public void createsAReminderWithoutADescription(String name, String title, String due) {
        createsAReminder(name, title, due);
    }

    @When("{word} creates a reminder with a title of {int} characters")
    public void createsAReminderWithATitleOf(String name, int length) {
        submitNew(name, "a".repeat(length), null, "2027-01-11", "09:00");
    }

    @When("{word} creates a reminder with a title of {int} spaces")
    public void createsAReminderWithATitleOfSpaces(String name, int length) {
        submitNew(name, " ".repeat(length), null, "2027-01-11", "09:00");
    }

    @When("{word} creates a reminder with the title {string}")
    public void createsAReminderWithTheTitle(String name, String title) {
        submitNew(name, title, null, "2027-01-11", "09:00");
    }

    @When("{word} creates a reminder with a description of {int} characters")
    public void createsAReminderWithADescriptionOf(String name, int length) {
        submitNew(name, "Pay rent", "a".repeat(length), "2027-01-11", "09:00");
    }

    @Given("{word} has filled in a valid new reminder")
    public void hasFilledInAValidNewReminder(String name) {
        fill(openForm(name), "Pay rent", "Transfer to owner", "2027-01-11", "09:00");
    }

    @When("{word} clears the {word} and saves")
    public void clearsAFieldAndSaves(String name, String field) {
        var site = phones.of(name);
        input(site, label(field)).fill("");
        save(site);
    }

    @When("{word} saves")
    public void saves(String name) {
        save(phones.of(name));
    }

    @Given("the server cannot save reminders")
    public void theServerCannotSaveReminders() {
        // the real database refuses every new row, so the real server fails; undone below
        db.sql("ALTER TABLE reminders ADD CONSTRAINT qa_cannot_save CHECK (false) NOT VALID").update();
        savingBroken = true;
    }

    @After
    public void letTheServerSaveAgain() {
        if (savingBroken) {
            db.sql("ALTER TABLE reminders DROP CONSTRAINT qa_cannot_save").update();
        }
    }

    @Then("the {word} is pointed out as missing")
    public void theFieldIsPointedOutAsMissing(String field) {
        var message = switch (field) {
            case "title" -> "Enter a title.";
            case "date" -> "Enter a full date: day, month and year.";
            case "time" -> "Enter a full time: hours and minutes.";
            default -> throw new IllegalArgumentException(field);
        };
        assertPointedOut(phones.of("Ani"), label(field), message);
    }

    @Then("{word} is told to choose a future time")
    public void isToldToChooseAFutureTime(String name) {
        assertPointedOut(phones.of(name), "Date", "This time has passed. Choose a future date and time.");
    }

    @Then("{word} sees an error")
    public void seesAnError(String name) {
        assertThat(status).isEqualTo(500);
        assertThat(phones.of(name).getByRole(AriaRole.ALERT))
                .hasText("We could not save your reminder. Check your connection and try again.");
    }

    @Then("the form still has everything {word} typed")
    public void theFormStillHasEverythingTyped(String name) {
        var site = phones.of(name);
        assertThat(site).hasURL(Pattern.compile("/reminders/new$"));
        typed.forEach((label, text) -> assertThat(input(site, label)).hasValue(text));
        assertThat(saved()).isEmpty();
    }

    @Then("the reminder is saved with those values")
    public void theReminderIsSavedWithThoseValues() {
        theReminderIsSaved();
    }

    @Then("the list shows the title exactly as {string}")
    public void theListShowsTheTitleExactlyAs(String title) {
        var rows = phones.of("Ani").getByRole(AriaRole.LISTITEM);
        assertThat(rows).hasCount(1);
        assertThat(rows.getByRole(AriaRole.HEADING)).hasText(title);
        assertThat(rows.locator("h2 *")).hasCount(0); // no markup was made of it
    }

    @When("{word} closes the site and opens it again")
    public void closesTheSiteAndOpensItAgain(String name) {
        phones.reopen(name);
    }

    @Given("{word} has another reminder {string} for {string}")
    public void hasAnotherReminderFor(String name, String title, String due) {
        hasAReminderFor(name, title, due);
        var ids = idsOf(title);
        assertThat(ids).hasSize(2);
        twin = ids.get(1);
    }

    @When("{word} deletes one of them and confirms")
    public void deletesOneOfThem(String name) {
        var site = phones.of(name);
        site.navigate("/");
        var rows = row(site, "Pay rent");
        assertThat(rows).hasCount(2);
        // same title and moment: the list orders by id, so the twin is the second row
        confirmDeletion(site, rows.nth(1));
        assertThat(rows).hasCount(1);
        assertThat(rows).isFocused(); // focus goes on from the row that took its place
    }

    @When("{word} deletes {string} and confirms")
    public void deletesAndConfirms(String name, String title) {
        var site = phones.of(name);
        site.navigate("/");
        confirmDeletion(site, row(site, title));
    }

    @Then("{string} is no longer in {word}'s list")
    public void isNoLongerInTheList(String title, String name) {
        assertThat(status).isEqualTo(204);
        var site = phones.of(name);
        // gone without a reload, and focus is not lost with the row
        assertThat(site.getByText("You have no reminders yet.")).isVisible();
        assertThat(row(site, title)).hasCount(0);
        assertThat(site.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1))).isFocused();
        site.reload(); // and gone on the server
        assertThat(site.getByText("You have no reminders yet.")).isVisible();
        assertThat(idsOf(title)).isEmpty();
    }

    @When("{word} chooses to delete {string} but does not confirm")
    public void choosesToDeleteButDoesNotConfirm(String name, String title) {
        var site = phones.of(name);
        site.navigate("/");
        var sentDeletes = new ArrayList<String>();
        site.onRequest(r -> {
            if (r.method().equals("DELETE")) {
                sentDeletes.add(r.url());
            }
        });
        stored = rows();
        var delete = deleteButton(row(site, title));
        var dialog = site.getByRole(AriaRole.DIALOG);
        var cancel = dialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Cancel"));

        delete.click();
        assertThat(cancel).isFocused(); // the safe choice first
        for (var key : List.of("Tab", "Tab", "Tab", "Shift+Tab", "Shift+Tab", "Shift+Tab")) {
            site.keyboard().press(key);
            // never on the page behind; body is where Chrome leaves focus while it is in the browser's own bar
            org.assertj.core.api.Assertions.assertThat((Boolean) site.evaluate(
                    "document.activeElement === document.body || !!document.activeElement.closest('dialog')"))
                    .as("focus after %s", key).isTrue();
        }
        site.keyboard().press("Escape");
        assertThat(dialog).hasCount(0);
        assertThat(delete).isFocused();

        delete.click();
        cancel.click();
        assertThat(dialog).hasCount(0);
        assertThat(delete).isFocused();
        org.assertj.core.api.Assertions.assertThat(sentDeletes).isEmpty();
    }

    @Then("{string} is still in {word}'s list")
    public void isStillInTheList(String title, String name) {
        var site = phones.of(name);
        site.reload();
        assertThat(row(site, title)).isVisible();
        org.assertj.core.api.Assertions.assertThat(rows()).isEqualTo(stored);
    }

    private static Locator deleteButton(Locator row) {
        return row.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Delete"));
    }

    /** Delete on this row, then Delete in the dialog; waits for the server's answer. */
    private void confirmDeletion(Page site, Locator row) {
        deleteButton(row).click();
        var dialog = site.getByRole(AriaRole.DIALOG);
        assertThat(dialog).isVisible();
        status = site.waitForResponse(
                r -> r.url().contains("/api/reminders/") && r.request().method().equals("DELETE"),
                () -> dialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Delete")).click())
                .status();
    }

    @Then("exactly {int} reminder {string} is in {word}'s list")
    public void exactlySoManyRemindersAreInTheList(int count, String title, String name) {
        assertThat(status).isEqualTo(204);
        assertThat(idsOf(title)).hasSize(count).doesNotContain(twin); // the other one stayed
        var site = phones.of(name);
        site.navigate("/");
        assertThat(row(site, title)).hasCount(count);
    }

    private List<Long> idsOf(String title) {
        return db.sql("SELECT id FROM reminders WHERE title = ? ORDER BY id").param(title).query(Long.class).list();
    }

    @Given("a visitor is not signed in")
    public void aVisitorIsNotSignedIn() {
        hasAReminderFor("Ani", "Pay rent", "2027-01-11 09:00"); // something a visitor could reach for
        var site = phones.open("visitor", phones.zone()); // loaded, so a refusal is not about the CSRF token
        assertThat(AccountSteps.api(site, "GET", "/api/account", null).status())
                .isEqualTo(401);
    }

    @When("the visitor sends a request to {}")
    public void theVisitorSendsARequestTo(String action) {
        var one = "/api/reminders/" + idsOf("Pay rent").getFirst();
        var site = phones.of("visitor");
        refusedRequest(401, () -> switch (action) {
            case "see the list" -> AccountSteps.api(site, "GET", "/api/reminders", null).status();
            case "create a reminder" -> AccountSteps.api(site, "POST", "/api/reminders", otherValues(site)).status();
            case "change a reminder" -> AccountSteps.api(site, "PUT", one, otherValues(site)).status();
            case "delete a reminder" -> AccountSteps.api(site, "DELETE", one, null).status();
            default -> throw new IllegalArgumentException(action);
        });
    }

    @When("{word} sends a request to {word} {string}")
    public void sendsARequestAbout(String name, String action, String title) {
        var one = "/api/reminders/" + idsOf(title).getFirst();
        var site = phones.of(name);
        refusedRequest(404, () -> switch (action) {
            case "see" -> AccountSteps.api(site, "GET", one, null).status();
            case "change" -> AccountSteps.api(site, "PUT", one, otherValues(site)).status();
            case "delete" -> AccountSteps.api(site, "DELETE", one, null).status();
            default -> throw new IllegalArgumentException(action);
        });
    }

    @Then("the server rejects the request")
    public void theServerRejectsTheRequest() {
        assertThat(status).isEqualTo(refusal);
        assertThat(rows()).isEqualTo(stored);
    }

    @Then("{string} is unchanged")
    public void isUnchanged(String title) {
        assertThat(rows()).isEqualTo(stored).anySatisfy(
                row -> assertThat(row).containsEntry("title", title));
    }

    private void refusedRequest(int expected, IntSupplier request) {
        refusal = expected;
        stored = rows();
        status = request.getAsInt();
    }

    private List<Map<String, Object>> rows() {
        return db.sql("SELECT * FROM reminders ORDER BY id").query().listOfRows();
    }

    /** A valid body that differs from every stored reminder, so that only the refusal keeps the data as it was. */
    private static Map<String, String> otherValues(Page site) {
        return Map.of("title", "Changed", "description", "Changed", "date", "2027-01-12", "time", "10:30",
                "timeZone", zoneOf(site));
    }

    private Page openForm(String name) {
        var site = phones.of(name);
        site.navigate("/");
        site.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("New reminder")).click();
        assertThat(input(site, "Title")).isVisible();
        return site;
    }

    private static String label(String field) {
        return switch (field) {
            case "title" -> "Title";
            case "description" -> "Description (optional)";
            case "date" -> "Date";
            case "time" -> "Time";
            default -> throw new IllegalArgumentException(field);
        };
    }

    private static Locator input(Page site, String label) {
        return site.getByLabel(label, new Page.GetByLabelOptions().setExact(true));
    }

    /** Also remembers what the reminder should be stored as. */
    private void fill(Page site, String title, String description, String date, String time) {
        typed = new LinkedHashMap<>();
        typed.put("Title", title);
        typed.put("Description (optional)", description == null ? "" : description);
        typed.put("Date", date);
        typed.put("Time", time);
        typed.forEach((label, text) -> input(site, label).fill(text));
        sent = new Saved(title, description,
                LocalDateTime.parse(date + "T" + time).atZone(phones.zone()).toInstant());
    }

    /** Presses Save and waits for the server's answer; after a success, for the list. */
    private void save(Page site) {
        status = site.waitForResponse(
                r -> r.url().contains("/api/reminders")
                        && (r.request().method().equals("POST") || r.request().method().equals("PUT")),
                () -> site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Save")).click()).status();
        if (status == 201 || status == 200) {
            assertThat(site).hasURL(Pattern.compile(":\\d+/$"));
        }
    }

    private void submitNew(String name, String title, String description, String date, String time) {
        var site = openForm(name);
        fill(site, title, description, date, time);
        earlier = saved();
        save(site);
    }

    /** This field is marked and described as wrong, and no other one is. */
    private void assertPointedOut(Page site, String label, String message) {
        assertThat(input(site, label)).hasAttribute("aria-invalid", "true");
        assertThat(input(site, label)).hasAccessibleDescription(message);
        assertThat(site.getByText(message)).isVisible();
        assertThat(site.locator("[aria-invalid]")).hasCount(1);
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
        var expected = new ArrayList<>(earlier);
        expected.add(sent); // exactly one more, with what was typed
        assertThat(saved()).containsExactlyInAnyOrderElementsOf(expected);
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
        var site = openChangeForm(name, title);
        changedField = field;
        assertThat(before).as("a field of a reminder: %s", field).containsKey(field);
        input(site, label(field)).fill(value);
        save(site);
    }

    @When("{word} changes only the title of {string} and saves")
    public void changesOnlyTheTitle(String name, String title) {
        changesOneField(name, "title", title, "Pay bills");
    }

    @Given("{word} has changed {string} to {string}")
    public void hasChanged(String name, String title, String due) {
        var parts = due.split(" ");
        var site = phones.of(name);
        var body = Map.of("title", title, "description", "Transfer to owner", "date", parts[0], "time", parts[1],
                "timeZone", zoneOf(site));
        var id = idsOf(title).getFirst();
        assertThat(AccountSteps.api(site, "PUT", "/api/reminders/" + id, body).status()).isEqualTo(200);
    }

    @When("{word} changes {string} to {string} and saves")
    public void changesTheMoment(String name, String title, String due) {
        var parts = due.split(" ");
        var site = openChangeForm(name, title);
        input(site, label("date")).fill(parts[0]);
        input(site, label("time")).fill(parts[1]);
        save(site);
        assertThat(status).isEqualTo(200);
    }

    @Given("{word} has deleted {string}")
    public void hasDeleted(String name, String title) {
        var id = idsOf(title).getFirst();
        assertThat(AccountSteps.api(phones.of(name), "DELETE", "/api/reminders/" + id, null).status()).isEqualTo(204);
    }

    @When("{word} opens {string} to change it")
    public void opensToChange(String name, String title) {
        openChangeForm(name, title);
    }

    @Then("the form shows its current title, description, date and time")
    public void theFormShowsTheCurrentValues() {
        var site = phones.of("Ani");
        for (var field : List.of("title", "description", "date", "time")) {
            assertThat(before.get(field)).isNotBlank(); // the form has something to show
            assertThat(input(site, label(field))).hasValue(before.get(field));
        }
    }

    @Given("{word} has typed a new title for {string}")
    public void hasTypedANewTitle(String name, String title) {
        input(openChangeForm(name, title), "Title").fill("Pay bills");
    }

    @When("{word} cancels")
    public void cancels(String name) {
        var site = phones.of(name);
        site.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Cancel").setExact(true)).click();
        // back on the list, loaded, with the reminder as it was
        assertThat(row(site, before.get("title"))).isVisible();
    }

    /** From the list, through the reminder's "Change" link; remembers what is stored now. */
    private Page openChangeForm(String name, String title) {
        before = fields(idsOf(title).getFirst());
        var site = phones.of(name);
        site.navigate("/");
        row(site, title).getByRole(AriaRole.LINK).click();
        assertThat(input(site, "Title")).hasValue(title); // the form is there and filled
        return site;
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
