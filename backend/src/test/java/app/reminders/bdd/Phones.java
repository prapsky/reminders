package app.reminders.bdd;

import app.reminders.FakePushService;
import com.google.gson.Gson;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.AriaRole;
import io.cucumber.java.After;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;

/**
 * The people and phones of one scenario, and its time. Steps take this class in their constructor. A phone is a fresh
 * browser context in the installed Google Chrome: own cookies, phone size, own time zone.
 */
public class Phones {
    private static Playwright playwright;
    private static Browser browser;

    private final TestClock clock;
    private final Environment environment;
    private final List<BrowserContext> contexts = new ArrayList<>();
    // the site, open on each named person's phone
    private final Map<String, Page> sites = new LinkedHashMap<>();
    private Page latest;
    private ZoneId zone;

    public Phones(TestClock clock, Environment environment) {
        this.clock = clock;
        this.environment = environment;
    }

    /** A new phone; its relative URLs go to the application. */
    public BrowserContext newPhone(ZoneId phoneZone) {
        var context = browser().newContext(new Browser.NewContextOptions()
                .setBaseURL("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                .setViewportSize(390, 844)
                .setDeviceScaleFactor(3)
                .setIsMobile(true)
                .setHasTouch(true)
                .setLocale("en-US") // not the language of the computer that runs the test
                .setTimezoneId(phoneZone.getId()));
        context.clock().setFixedTime(clock.millis()); // Date stands still like the server, timers still run
        contexts.add(context);
        return context;
    }

    /** This person's new phone with the site open and loaded. */
    Page open(String name, ZoneId phoneZone) {
        latest = newPhone(phoneZone).newPage();
        latest.navigate("/");
        waitForSignInPage(latest); // loaded, so the CSRF cookie is there
        sites.put(name, latest);
        return latest;
    }

    /** This person closes the site and opens it again on the same phone: same cookies, nothing else left. */
    void reopen(String name) {
        var context = of(name).context();
        of(name).close();
        latest = context.newPage();
        latest.navigate("/");
        sites.put(name, latest);
    }

    /** A new phone has no session, so the loaded site shows the sign-in page. */
    static void waitForSignInPage(Page site) {
        site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign in")).waitFor();
    }

    /**
     * Gives this signed-in site's session a phone on the fake push service, as PUT /api/phone from that browser does.
     * What it is sent: {@code received()} of the result.
     */
    FakePushService.Phone allowNotifications(Page site) {
        var phone = FakePushService.shared().newPhone();
        var reply = AccountSteps.api(site, "PUT", "/api/phone",
                new Gson().fromJson(phone.subscription(), Map.class));
        if (reply.status() != 204) {
            throw new AssertionError("the phone was not stored: " + reply.status());
        }
        return phone;
    }

    /** The site on this person's phone. */
    Page of(String name) {
        var site = sites.get(name);
        if (site == null) {
            throw new IllegalStateException(name + " has no phone in this scenario");
        }
        return site;
    }

    /** "That phone": the one opened last. */
    Page latest() {
        return latest;
    }

    /** Server and every phone, those opened later too. */
    public void setTime(Instant instant) {
        clock.set(instant);
        contexts.forEach(c -> c.clock().setFixedTime(instant.toEpochMilli()));
    }

    /** The time of server and phones. */
    Instant now() {
        return clock.instant();
    }

    /** The zone that times in the feature file are written in: the one the first step names. */
    public ZoneId zone() {
        return zone;
    }

    void zone(ZoneId featureZone) {
        zone = featureZone;
    }

    @After
    public void closeAll() {
        contexts.forEach(BrowserContext::close);
    }

    private static Browser browser() {
        if (browser == null) {
            playwright = Playwright.create(new Playwright.CreateOptions()
                    .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
            browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chrome"));
        }
        return browser;
    }

    static void close() {
        if (playwright != null) {
            playwright.close();
        }
    }
}
