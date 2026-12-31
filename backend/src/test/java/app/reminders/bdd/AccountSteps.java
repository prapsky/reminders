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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Accounts and sessions. A name's address is name@example.com unless the step says another. */
public class AccountSteps {
    private static final String PASSWORD = "abcd1234"; // 8 characters, the shortest allowed
    private static final Map<String, String> FIELD_LABELS = Map.of("email", "Email", "password", "Password");

    private final Phones phones;
    private final JdbcClient db;
    private final List<String> accounts = new ArrayList<>(); // the addresses the Given steps gave an account
    private Response signUp; // the server's answer to the last use of the create-account page

    public AccountSteps(Phones phones, JdbcClient db) {
        this.phones = phones;
        this.db = db;
    }

    @Given("{string} is signed in on a phone in time zone {string}")
    public void isSignedInOnAPhone(String name, String zone) {
        createAccount(phones.open(name, ZoneId.of(zone)), address(name));
    }

    // Real as far as the product goes today: only the browser permission. The notification tickets (22 to 26)
    // add the push subscription that the site then sends to the server.
    @Given("that phone allows notifications")
    public void thatPhoneAllowsNotifications() {
        var site = phones.latest();
        site.context().grantPermissions(List.of("notifications"));
        assertThat(site.evaluate("Notification.permission")).isEqualTo("granted");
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
        assertThat(signUp.status()).isEqualTo(400);
        assertThat(userAddresses()).containsExactlyElementsOf(accounts);
    }

    @Then("no second account is created")
    public void noSecondAccountIsCreated() {
        assertThat(signUp.status()).isEqualTo(409);
        assertThat(userAddresses()).containsExactlyElementsOf(accounts);
    }

    @Then("{word} sees that the {word} is wrong")
    public void seesThatTheFieldIsWrong(String name, String field) {
        var site = phones.of(name);
        var wrong = site.getByLabel(FIELD_LABELS.get(field), new Page.GetByLabelOptions().setExact(true));
        var other = site.getByLabel(FIELD_LABELS.get(field.equals("email") ? "password" : "email"),
                new Page.GetByLabelOptions().setExact(true));
        assertThat(wrong).hasAttribute("aria-invalid", "true");
        assertThat(other).not().hasAttribute("aria-invalid", "true");
        // the message is at that field, on screen, and read with it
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

    // The sign-in page is ticket 13: the attempts go from the phone's page to the real API.
    @When("{word} signs in with a wrong password too many times")
    public void signsInWithAWrongPasswordTooManyTimes(String name) {
        for (int i = 0; i < 5; i++) { // PLAN.md decision 9
            assertThat(signIn(name, "wrong-password").status()).as("attempt %d", i + 1).isEqualTo(401);
        }
    }

    // Ticket 13 adds the message on the page.
    @Then("{word} must wait before trying again")
    public void mustWaitBeforeTryingAgain(String name) {
        var refused = signIn(name, PASSWORD); // the right one
        assertThat(refused.status()).isEqualTo(429);
        assertThat(refused.body()).contains("too_many_attempts");
        assertThat(refused.retryAfter()).isEqualTo("900"); // the clock stands still
        assertThat(api(phones.of(name), "GET", "/api/account", null).status()).isEqualTo(401);
        // and it is a wait, not a locked account
        phones.setTime(phones.now().plus(Duration.ofMinutes(15)));
        assertThat(signIn(name, PASSWORD).status()).isEqualTo(200);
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
        accounts.add(email);
    }

    private void useTheCreateAccountPage(Page site, String email, String password) {
        site.navigate("/sign-up");
        site.getByLabel("Email", new Page.GetByLabelOptions().setExact(true)).fill(email);
        site.getByLabel("Password", new Page.GetByLabelOptions().setExact(true)).fill(password);
        signUp = site.waitForResponse(
                r -> r.url().endsWith("/api/account") && r.request().method().equals("POST"),
                () -> site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Create account")).click());
    }

    private ApiAnswer signIn(String name, String password) {
        return api(phones.of(name), "POST", "/api/session", Map.of("email", address(name), "password", password));
    }

    private record ApiAnswer(int status, String retryAfter, String body) {}

    /** A request from the phone's own page: its cookies and its CSRF token, as the site sends them. */
    private static ApiAnswer api(Page site, String method, String path, Map<String, String> body) {
        var answer = (Map<?, ?>) site.evaluate("""
                async ([method, path, body]) => {
                  const token = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1] ?? ''
                  const response = await fetch(path, {
                    method,
                    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token },
                    body: body ? JSON.stringify(body) : undefined,
                  })
                  return {
                    status: response.status,
                    retryAfter: response.headers.get('Retry-After'),
                    body: await response.text(),
                  }
                }
                """, Arrays.asList(method, path, body));
        return new ApiAnswer((Integer) answer.get("status"), (String) answer.get("retryAfter"), (String) answer.get("body"));
    }
}
