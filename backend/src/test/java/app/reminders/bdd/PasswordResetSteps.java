package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import app.reminders.MailQueue;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Resetting a forgotten password, through the pages and the mail that was caught. */
public class PasswordResetSteps {
    private static final String OLD = "abcd1234";
    private static final String NEW = "new-password-1";
    private static final String SENT = "If that email address has an account, we have sent it a link to set a new "
            + "password. The link works once, for 1 hour.";
    // the configured address; the path and fragment are opened on this run's own port
    private static final Pattern LINK = Pattern.compile("http://localhost:8080(/reset-password#token=[A-Za-z0-9_-]{43})\\s");

    private final Phones phones;
    private final JdbcClient db;
    private final MailQueue queue;
    private Page other; // Dewi's other phone, signed in
    private String link; // path and fragment of the mailed link
    private String passwordThatStays; // what must still be the password after a dead link
    private String hashBefore;
    private String visitorSaw;
    private int mailsBefore;

    public PasswordResetSteps(Phones phones, JdbcClient db, MailQueue queue) {
        this.phones = phones;
        this.db = db;
        this.queue = queue;
    }

    @Given("{string} has an account and is signed in on another phone")
    public void isSignedInOnAnotherPhone(String name) {
        other = phones.newPhone(phones.zone()).newPage();
        other.navigate("/");
        Phones.waitForSignInPage(other);
        createAccount(other, name);
        phones.allowNotifications(other);
        assertThat(count("phones")).isEqualTo(1);
        phones.open(name, phones.zone()); // the phone in the hand, signed out
    }

    @Given("{string} has a password reset link that was already used")
    public void hasAUsedLink(String name) {
        hasALink(name);
        setTheNewPassword(name, link, NEW, 204);
        passwordThatStays = NEW;
        hashBefore = hash();
    }

    @Given("{string} has a password reset link that was sent more than 1 hour ago")
    public void hasAnOldLink(String name) {
        hasALink(name);
        phones.setTime(phones.now().plus(Duration.ofHours(1).plusSeconds(1)));
        passwordThatStays = OLD;
        hashBefore = hash();
    }

    private void hasALink(String name) {
        var site = phones.open(name, phones.zone());
        createAccount(site, name);
        assertThat(api(site, "DELETE", "/api/session", null).status()).isEqualTo(204);
        asksForALink(name);
    }

    @When("{word} asks for a password reset link")
    public void asksForALink(String name) {
        int before = App.MAIL.mails().size();
        assertThat(askFor(phones.of(name), address(name))).contains(SENT);
        var mails = mailsAfterAllIsSent();
        assertThat(mails).hasSize(before + 1);
        String mail = mails.getLast();
        assertThat(mail).startsWith("To: " + address(name) + "\n");
        var found = LINK.matcher(mail);
        assertThat(found.find()).as("a link in the mail").isTrue();
        link = found.group(1);
    }

    @When("{word} sets a new password with the link from the email")
    public void setsANewPassword(String name) {
        setTheNewPassword(name, link, NEW, 204);
        assertThat(phones.of(name).getByText("Your new password is set. Sign in with it.")).isVisible();
    }

    @When("{word} tries to set a new password with the link")
    public void triesToSetANewPassword(String name) {
        setTheNewPassword(name, link, "other-password-2", 400);
    }

    @Then("{word} can sign in with the new password")
    public void canSignInWithTheNewPassword(String name) {
        assertThat(signIn(name, NEW)).isEqualTo(200);
    }

    @Then("{word} cannot sign in with the old password")
    public void cannotSignInWithTheOldPassword(String name) {
        assertThat(signIn(name, OLD)).isEqualTo(401);
    }

    @Then("{word} is signed out on the other phone")
    public void isSignedOutOnTheOtherPhone(String name) {
        assertThat(api(other, "GET", "/api/account", null).status()).isEqualTo(401);
        other.reload();
        Phones.waitForSignInPage(other);
        assertThat(count("phones")).as("phones that still get notifications").isZero();
    }

    @Then("the password is not changed")
    public void thePasswordIsNotChanged() {
        assertThat(hash()).isEqualTo(hashBefore);
        assertThat(signIn("Dewi", "other-password-2")).isEqualTo(401);
        assertThat(signIn("Dewi", passwordThatStays)).isEqualTo(200);
    }

    @Then("{word} can ask for a new link")
    public void canAskForANewLink(String name) {
        var site = phones.of(name);
        // the dead link's page again: the sign-ins above left it
        assertThat(api(site, "DELETE", "/api/session", null).status()).isEqualTo(204);
        setTheNewPassword(name, link, "other-password-2", 400);
        var ask = site.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Ask for a new link"));
        assertThat(ask).isVisible();
        ask.click();
        int before = App.MAIL.mails().size();
        assertThat(send(site, address(name))).contains(SENT);
        var mails = mailsAfterAllIsSent();
        assertThat(mails).hasSize(before + 1);
        // and the new link works
        var found = LINK.matcher(mails.getLast());
        assertThat(found.find()).isTrue();
        assertThat(found.group(1)).isNotEqualTo(link);
        setTheNewPassword(name, found.group(1), "third-password-3", 204);
    }

    @When("a visitor asks for a password reset link for an email that has no account")
    public void aVisitorAsksForAnUnknownEmail() {
        // somebody has an account, so "no email" is about this address and not about an idle mail server
        var elsewhere = phones.newPhone(phones.zone()).newPage();
        elsewhere.navigate("/");
        Phones.waitForSignInPage(elsewhere);
        createAccount(elsewhere, "Dewi");
        var site = phones.open("visitor", phones.zone());
        mailsBefore = App.MAIL.mails().size();
        visitorSaw = askFor(site, "nobody@example.com");
    }

    @Then("no email is sent")
    public void noEmailIsSent() {
        assertThat(mailsAfterAllIsSent()).hasSize(mailsBefore);
    }

    @Then("the visitor sees the same message as for an email that has an account")
    public void seesTheSameMessage() {
        var second = phones.open("second visitor", phones.zone());
        String forAnAccount = askFor(second, address("Dewi"));
        // the same path does send a mail when there is an account
        assertThat(mailsAfterAllIsSent()).hasSize(mailsBefore + 1);
        assertThat(visitorSaw).contains(SENT).isEqualTo(forAnAccount);
    }

    /** From the sign-in page to the message that takes the form's place. */
    private static String askFor(Page site, String email) {
        site.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Forgot your password?")).click();
        return send(site, email);
    }

    /** What the page shows after the form, whatever it is. */
    private static String send(Page site, String email) {
        site.getByLabel("Email", new Page.GetByLabelOptions().setExact(true)).fill(email);
        Response reply = site.waitForResponse(r -> r.url().endsWith("/api/password-reset-requests"),
                () -> site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Send link")).click());
        assertThat(reply.status()).isEqualTo(202);
        assertThat(site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Send link"))).hasCount(0);
        return site.locator("main").innerText();
    }

    private void setTheNewPassword(String name, String path, String password, int expected) {
        var site = phones.of(name);
        site.navigate("about:blank"); // so that the link loads the site, as from a mail
        site.navigate("http://localhost:" + phones.port() + path);
        site.getByLabel("New password", new Page.GetByLabelOptions().setExact(true)).fill(password);
        var reply = site.waitForResponse(r -> r.url().endsWith("/api/password-resets"),
                () -> site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Set password")).click());
        assertThat(reply.status()).isEqualTo(expected);
        if (expected == 400) {
            assertThat(reply.text()).isEqualTo("{\"error\":\"link_not_valid\",\"fields\":{}}");
            assertThat(site.getByText("This link does not work.")).isVisible();
        }
    }

    private int signIn(String name, String password) {
        var site = phones.of(name);
        site.navigate("/");
        // a phone that is still signed in has no sign-in page
        api(site, "DELETE", "/api/session", null);
        site.navigate("/sign-in");
        site.getByLabel("Email", new Page.GetByLabelOptions().setExact(true)).fill(address(name));
        site.getByLabel("Password", new Page.GetByLabelOptions().setExact(true)).fill(password);
        return site.waitForResponse(
                r -> r.url().endsWith("/api/session") && r.request().method().equals("POST"),
                () -> site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign in")).click())
                .status();
    }

    private static void createAccount(Page site, String name) {
        var body = Map.of("email", address(name), "password", OLD);
        assertThat(api(site, "POST", "/api/account", body).status()).isEqualTo(201);
    }

    private static AccountSteps.ApiAnswer api(Page site, String method, String path, Map<String, String> body) {
        return AccountSteps.api(site, method, path, body);
    }

    private List<String> mailsAfterAllIsSent() {
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (queue.pending() > 0) {
            assertThat(System.nanoTime()).as("the mail queue is still busy").isLessThan(deadline);
            Thread.onSpinWait();
        }
        return App.MAIL.mails();
    }

    private String hash() {
        return db.sql("SELECT password_hash FROM users WHERE email = 'dewi@example.com'").query(String.class).single();
    }

    private int count(String table) {
        return db.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private static String address(String name) {
        return name.toLowerCase(Locale.ROOT) + "@example.com";
    }
}
