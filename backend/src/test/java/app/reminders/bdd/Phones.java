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
import java.util.concurrent.CopyOnWriteArrayList;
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
    private final List<Page> allowed = new ArrayList<>(); // sites on which notifications were allowed
    // and the phone on the fake push service that each of them got
    private final Map<Page, FakePushService.Phone> connected = new LinkedHashMap<>();
    private final List<Arrival> arrivals = new CopyOnWriteArrayList<>();
    private ZoneId zone;

    public Phones(TestClock clock, Environment environment) {
        this.clock = clock;
        this.environment = environment;
    }

    String port() {
        return environment.getRequiredProperty("local.server.port");
    }

    /** A new phone; its relative URLs go to the application. */
    public BrowserContext newPhone(ZoneId phoneZone) {
        return newPhone(phoneZone, null);
    }

    private BrowserContext newPhone(ZoneId phoneZone, String cookiesAndStorage) {
        var context = browser().newContext(new Browser.NewContextOptions()
                .setStorageState(cookiesAndStorage)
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

    /** The permission the browser itself holds; the phone on the push service follows at {@link #connect()}. */
    void allow(Page site) {
        site.context().grantPermissions(List.of("notifications"));
        allowed.add(site);
    }

    /**
     * Stands in for the subscription the site makes on a real phone: every site that allowed notifications gets a phone
     * on the fake push service. Not at once, because "is warned that it will not notify" needs none to be stored.
     */
    void connect() {
        for (var site : allowed) {
            connected.computeIfAbsent(site, s -> {
                var phone = allowNotifications(s);
                phone.meanwhile(message -> arrivals.add(new Arrival(phone, message, clock.instant())));
                return phone;
            });
        }
    }

    /** The fake phones of this scenario, in the order notifications were allowed. */
    List<FakePushService.Phone> pushPhones() {
        return List.copyOf(connected.values());
    }

    /** What reached any phone under this title, with the server's time when it did. */
    List<Arrival> arrivals(String title) {
        return arrivals.stream().filter(a -> a.message().title().equals(title)).toList();
    }

    record Arrival(FakePushService.Phone phone, FakePushService.Message message, Instant at) {}

    /** The same phone, now in another time zone: its cookies and what it allowed stay. */
    void move(String name, ZoneId newZone) {
        var old = of(name);
        var site = newPhone(newZone, old.context().storageState()).newPage();
        site.navigate("/");
        if (allowed.remove(old)) {
            allow(site);
            var phone = connected.remove(old);
            if (phone != null) {
                connected.put(site, phone);
            }
        }
        old.context().close();
        contexts.remove(old.context());
        sites.put(name, site);
        latest = site;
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
