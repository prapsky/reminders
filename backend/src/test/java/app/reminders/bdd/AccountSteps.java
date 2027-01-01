package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;

public class AccountSteps {
    private static final String PASSWORD = "abcd1234";
    private static final int FAILURES_BEFORE_WAIT = 5;
    private static final Map<String, String> FIELD_LABELS = Map.of("email", "Email", "password", "Password");

    private final Phones phones;
    private final JdbcClient db;
    private final List<String> addressesWithAccount = new ArrayList<>();
    private Response signUpAnswer;
    private Attempt lastAttempt;
    private Response signInAnswer;

    public AccountSteps(Phones phones, JdbcClient db) {
        this.phones = phones;
        this.db = db;
    }

    @Given("{string} is signed in on a phone in time zone {string}")
    public void isSignedInOnAPhone(String name, String zone) {
        createAccount(phones.open(name, ZoneId.of(zone)), address(name));
    }

    // Only the browser permission here: Chrome cannot subscribe to the fake push service, so Phones.connect() does
    // that part when the time moves.
    @Given("that phone allows notifications")
    public void thatPhoneAllowsNotifications() {
        var site = phones.latest();
        phones.allow(site);
        assertThat(site.evaluate("Notification.permission")).isEqualTo("granted");
    }

    @Given("{word} is also signed in on a second phone that allows notifications")
    public void isAlsoSignedInOnASecondPhone(String name) {
        var site = phones.newPhone(phones.zone()).newPage();
        site.navigate("/");
        Phones.waitForSignInPage(site);
        var account = Map.of("email", address(name), "password", PASSWORD);
        assertThat(api(site, "POST", "/api/session", account).status()).isEqualTo(200);
        phones.allow(site);
    }

    @Given("{string} has never used the site")
    public void hasNeverUsedTheSite(String name) {
        assertThat(userAddresses()).doesNotContain(address(name));
        phones.open(name, phones.zone());
    }

    @Given("{string} has an account with email {string}")
    public void hasAnAccount(String name, String email) {
        createAccount(phones.open(name, phones.zone()), email);
    }

    @Given("{string} has an account and is signed out")
    public void hasAnAccountAndIsSignedOut(String name) {
        var site = phones.open(name, phones.zone());
        createAccount(site, address(name));
        assertThat(api(site, "DELETE", "/api/session", null).status()).isEqualTo(204);
        assertThat(api(site, "GET", "/api/account", null).status()).isEqualTo(401);
        site.navigate("/");
        Phones.waitForSignInPage(site);
    }

    @When("{word} creates an account with email {string} and a password of {int} characters")
    public void createsAnAccount(String name, String email, int length) {
        useTheCreateAccountPage(phones.of(name), email, "a".repeat(length));
    }

    @Then("an account is created for {word}")
    public void anAccountIsCreatedFor(String name) {
        assertThat(signUpAnswer.status()).isEqualTo(201);
        addressesWithAccount.add(address(name));
        assertThat(userAddresses()).containsExactlyElementsOf(addressesWithAccount);
    }

    @Then("{word} is signed in and sees an empty list")
    public void isSignedInAndSeesAnEmptyList(String name) {
        var site = phones.of(name);
        assertThat(signOutButton(site)).isVisible();
        assertThat(site.getByText("You have no reminders yet.")).isVisible();
        assertThat(site.getByRole(AriaRole.LISTITEM)).hasCount(0);
        assertThat(api(site, "GET", "/api/account", null).status()).isEqualTo(200);
    }

    @Given("{word} has signed out")
    public void hasSignedOut(String name) {
        phones.connect(); // subscribed before the sign-out, or "no notification" afterwards would prove nothing
        var site = phones.of(name);
        site.navigate("/");
        signOutButton(site).click();
        Phones.waitForSignInPage(site);
        assertThat(api(site, "GET", "/api/account", null).status()).isEqualTo(401);
    }

    @Given("{word} has signed out on the first phone")
    public void hasSignedOutOnTheFirstPhone(String name) {
        hasSignedOut(name);
    }

    @Given("{string} has signed in on the same phone")
    public void hasSignedInOnTheSamePhone(String name) {
        var elsewhere = phones.newPhone(phones.zone()).newPage();
        elsewhere.navigate("/");
        Phones.waitForSignInPage(elsewhere);
        createAccount(elsewhere, address(name));
        var site = phones.latest();
        assertThat(useTheSignInPage(site, new Attempt(address(name), PASSWORD)).status()).isEqualTo(200);
        assertThat(signOutButton(site)).isVisible();
    }

    @When("{word} deletes their account")
    public void deletesTheirAccount(String name) {
        phones.connect();
        assertThat(rows()).containsEntry("users", 1L).containsEntry("reminders", 1L).containsEntry("phones", 1L)
                .containsEntry("spring_session", 1L);
        var site = phones.of(name);
        site.navigate("/");
        var delete = new Page.GetByRoleOptions().setName("Delete account").setExact(true);
        site.getByRole(AriaRole.BUTTON, delete).click();
        var question = site.getByRole(AriaRole.DIALOG);
        assertThat(question).containsText("reminders will be deleted");
        var deleted = site.waitForResponse(
                r -> r.url().endsWith("/api/account") && r.request().method().equals("DELETE"),
                () -> question.getByRole(AriaRole.BUTTON,
                        new Locator.GetByRoleOptions().setName("Delete account").setExact(true)).click());
        assertThat(deleted.status()).isEqualTo(204);
        Phones.waitForSignInPage(site);
    }

    @Then("{word}'s account and reminders are permanently deleted")
    public void accountAndRemindersArePermanentlyDeleted(String name) {
        assertThat(rows()).containsKeys("users", "reminders", "phones", "deliveries", "spring_session")
                .allSatisfy((table, count) -> assertThat(count).as(table).isZero());
        var site = phones.of(name);
        assertThat(useTheSignInPage(site, new Attempt(address(name), PASSWORD)).status()).isEqualTo(401);
    }

    private Map<String, Long> rows() {
        var rows = new LinkedHashMap<String, Long>();
        db.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history'")
                .query(String.class)
                .list()
                // the count of sign-ups is the network address's, not a user's
                .forEach(table -> rows.put(table, db.sql("SELECT count(*) FROM " + table
                                + (table.equals("sign_in_failures") ? " WHERE email <> 'sign-up'" : ""))
                        .query(Long.class)
                        .single()));
        return rows;
    }

    @When("{word} signs in with their email and password")
    public void signsInWithTheirEmailAndPassword(String name) {
        signInAnswer = useTheSignInPage(phones.of(name), new Attempt(address(name), PASSWORD));
        assertThat(signInAnswer.status()).isEqualTo(200);
    }

    @When("{word} signs in with a wrong password")
    public void signsInWithAWrongPassword(String name) {
        lastAttempt = new Attempt(address(name), "wrong-password");
        signInAnswer = useTheSignInPage(phones.of(name), lastAttempt);
    }

    @When("{word} signs in with an email that has no account")
    public void signsInWithAnEmailThatHasNoAccount(String name) {
        lastAttempt = new Attempt("nobody@example.com", PASSWORD);
        assertThat(userAddresses()).doesNotContain(lastAttempt.email());
        signInAnswer = useTheSignInPage(phones.of(name), lastAttempt);
    }

    @Then("{word} stays signed out and can try again")
    public void staysSignedOutAndCanTryAgain(String name) {
        var site = phones.of(name);
        assertThat(signInAnswer.status()).isEqualTo(401);
        assertThat(site).hasURL(Pattern.compile("/sign-in$"));
        assertThat(api(site, "GET", "/api/account", null).status()).isEqualTo(401);
        assertThat(useTheSignInPage(site, lastAttempt).status()).isEqualTo(401);
    }

    @Then("{word} sees a message that does not say which of the two was wrong")
    public void seesAMessageThatDoesNotSayWhichWasWrong(String name) {
        var site = phones.of(name);
        assertThat(signInAnswer.text()).isEqualTo("{\"error\":\"wrong_credentials\",\"fields\":{}}");
        assertThat(site.getByRole(AriaRole.ALERT)).hasText("The email address or password is not correct.");
        assertThat(field(site, "Email")).not().hasAttribute("aria-invalid", "true");
        assertThat(field(site, "Password")).not().hasAttribute("aria-invalid", "true");
        assertThat(useTheSignInPage(site, new Attempt(address(name), PASSWORD)).status()).isEqualTo(200);
        assertThat(signOutButton(site)).isVisible();
    }

    @When("{word} tries to create an account with email {string} and password {string}")
    public void triesToCreateAnAccount(String name, String email, String password) {
        useTheCreateAccountPage(phones.of(name), email, password);
    }

    @When("a visitor tries to create an account with email {string}")
    public void aVisitorTriesToCreateAnAccount(String email) {
        useTheCreateAccountPage(phones.open("visitor", phones.zone()), email, PASSWORD);
    }

    @Then("no account is created")
    public void noAccountIsCreated() {
        assertThat(signUpAnswer.status()).isEqualTo(400);
        assertThat(userAddresses()).containsExactlyElementsOf(addressesWithAccount);
    }

    @Then("no second account is created")
    public void noSecondAccountIsCreated() {
        assertThat(signUpAnswer.status()).isEqualTo(409);
        assertThat(userAddresses()).containsExactlyElementsOf(addressesWithAccount);
    }

    @Then("{word} sees that the {word} is wrong")
    public void seesThatTheFieldIsWrong(String name, String field) {
        var site = phones.of(name);
        var wrong = site.getByLabel(FIELD_LABELS.get(field), new Page.GetByLabelOptions().setExact(true));
        var other = site.getByLabel(FIELD_LABELS.get(field.equals("email") ? "password" : "email"),
                new Page.GetByLabelOptions().setExact(true));
        assertThat(wrong).hasAttribute("aria-invalid", "true");
        assertThat(other).not().hasAttribute("aria-invalid", "true");
        var message = site.locator(".field").filter(new Locator.FilterOptions().setHas(wrong))
                .locator(".error");
        assertThat(message).isVisible();
        assertThat(message).containsText(Pattern.compile(field.equals("email") ? "email address" : "password|characters"));
        assertThat(wrong).hasAttribute("aria-describedby", Pattern.compile(message.getAttribute("id") + "$"));
        assertThat(api(site, "GET", "/api/account", null).status()).isEqualTo(401);
    }

    @Then("the visitor is told to sign in instead")
    public void theVisitorIsToldToSignInInstead() {
        var site = phones.of("visitor");
        assertThat(site.getByText("This email address already has an account.")).isVisible();
        assertThat(api(site, "GET", "/api/account", null).status()).isEqualTo(401);
        var link = site.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Sign in instead"));
        link.click();
        assertThat(site).hasURL(Pattern.compile("/sign-in$"));
    }

    @When("{word} signs in with a wrong password too many times")
    public void signsInWithAWrongPasswordTooManyTimes(String name) {
        for (int i = 0; i < FAILURES_BEFORE_WAIT; i++) {
            signsInWithAWrongPassword(name);
            assertThat(signInAnswer.status()).as("attempt %d", i + 1).isEqualTo(401);
        }
    }

    @Then("{word} must wait before trying again")
    public void mustWaitBeforeTryingAgain(String name) {
        var site = phones.of(name);
        var right = new Attempt(address(name), PASSWORD);
        var refused = useTheSignInPage(site, right);
        assertThat(refused.status()).isEqualTo(429);
        assertThat(refused.text()).contains("too_many_attempts");
        assertThat(refused.headerValue("retry-after")).isEqualTo("900");
        assertThat(site.getByRole(AriaRole.ALERT))
                .hasText("Too many failed sign-ins. Try again in 15 minutes.");
        assertThat(api(site, "GET", "/api/account", null).status()).isEqualTo(401);
        phones.setTime(phones.now().plus(Duration.ofMinutes(15)));
        assertThat(useTheSignInPage(site, right).status()).isEqualTo(200);
        assertThat(signOutButton(site)).isVisible();
    }

    private static Response useTheSignInPage(Page site, Attempt lastAttempt) {
        field(site, "Email").fill(lastAttempt.email());
        field(site, "Password").fill(lastAttempt.password());
        return site.waitForResponse(
                r -> r.url().endsWith("/api/session") && r.request().method().equals("POST"),
                () -> site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign in")).click());
    }

    private static Locator field(Page site, String label) {
        return site.getByLabel(label, new Page.GetByLabelOptions().setExact(true));
    }

    private static Locator signOutButton(Page site) {
        return site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign out"));
    }

    private static String address(String name) {
        return name.toLowerCase(Locale.ROOT) + "@example.com";
    }

    private List<String> userAddresses() {
        return db.sql("SELECT email FROM users ORDER BY id").query(String.class).list();
    }

    private void createAccount(Page site, String email) {
        var created = api(site, "POST", "/api/account", Map.of("email", email, "password", PASSWORD));
        assertThat(created.status()).isEqualTo(201);
        addressesWithAccount.add(email);
    }

    private void useTheCreateAccountPage(Page site, String email, String password) {
        site.navigate("/sign-up");
        site.getByLabel("Email", new Page.GetByLabelOptions().setExact(true)).fill(email);
        site.getByLabel("Password", new Page.GetByLabelOptions().setExact(true)).fill(password);
        signUpAnswer = site.waitForResponse(
                r -> r.url().endsWith("/api/account") && r.request().method().equals("POST"),
                () -> site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Create account")).click());
    }

    private record Attempt(String email, String password) {}

    record ApiAnswer(int status) {}

    static ApiAnswer api(Page site, String method, String path, Map<String, String> body) {
        var signInAnswer = (Map<?, ?>) site.evaluate("""
                async ([method, path, body]) => {
                  const token = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1] ?? ''
                  const response = await fetch(path, {
                    method,
                    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token },
                    body: body ? JSON.stringify(body) : undefined,
                  })
                  return { status: response.status }
                }
                """, Arrays.asList(method, path, body));
        return new ApiAnswer((Integer) signInAnswer.get("status"));
    }
}
