package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import org.springframework.jdbc.core.simple.JdbcClient;

/** What a phone that cannot show notifications is told. */
public class NotificationSteps {
    private final Phones phones;
    private final JdbcClient db;

    public NotificationSteps(Phones phones, JdbcClient db) {
        this.phones = phones;
        this.db = db;
    }

    /** Chrome itself answers "denied", as after a refusal; a test cannot press the button of the browser's own prompt. */
    @Given("{word} refused permission to send notifications")
    public void refusedPermission(String name) {
        var site = phones.of(name);
        site.context().clearPermissions();
        var cdp = site.context().newCDPSession(site);
        var permission = new JsonObject();
        permission.addProperty("name", "notifications");
        var arguments = new JsonObject();
        arguments.add("permission", permission);
        arguments.addProperty("setting", "denied");
        arguments.addProperty("browserContextId", cdp.send("Target.getTargetInfo")
                .getAsJsonObject("targetInfo").get("browserContextId").getAsString());
        cdp.send("Browser.setPermission", arguments);
        assertThat(site.evaluate("Notification.permission")).isEqualTo("denied");
    }

    /** As an iPhone browser tab: none of the two is there. */
    @Given("{word}'s browser does not support notifications")
    public void browserWithoutSupport(String name) {
        var site = phones.of(name);
        site.context().addInitScript("delete window.PushManager; delete window.Notification");
        site.reload();
        assertThat(site.evaluate("'PushManager' in window || 'Notification' in window")).isEqualTo(false);
    }

    /** On the list, where saving leads, next to the saved reminder; and no phone is stored that would be notified. */
    @Then("{word} is warned that it will not notify")
    public void isWarned(String name) {
        Page site = phones.of(name);
        assertThat(site.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Dentist"))).isVisible();
        var warning = site.getByRole(AriaRole.STATUS).getByText("will not notify");
        assertThat(warning).isVisible();
        assertThat(warning).isInViewport();
        assertThat(db.sql("SELECT count(*) FROM phones").query(Long.class).single()).isZero();
    }
}
