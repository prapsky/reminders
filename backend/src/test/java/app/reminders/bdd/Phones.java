package app.reminders.bdd;

import app.reminders.support.FakePushService;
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

/** The people, phones and time of one scenario. A phone is a fresh browser context in the installed Google Chrome. */
public class Phones {
    private static Playwright playwright;
    private static Browser browser;

    private final TestClock clock;
    private final Environment environment;
    private final List<BrowserContext> contexts = new ArrayList<>();
    private final Map<String, Page> sites = new LinkedHashMap<>();
    private Page latest;
    private final List<Page> allowed = new ArrayList<>();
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
                .setLocale("en-US")
                .setTimezoneId(phoneZone.getId()));
        context.clock().setFixedTime(clock.millis()); // Date stands still like the server, timers still run
        contexts.add(context);
        return context;
    }

    Page open(String name, ZoneId phoneZone) {
        latest = newPhone(phoneZone).newPage();
        latest.navigate("/");
        waitForSignInPage(latest);
        sites.put(name, latest);
        return latest;
    }

    void reopen(String name) {
        var context = of(name).context();
        of(name).close();
        latest = context.newPage();
        latest.navigate("/");
        sites.put(name, latest);
    }

    static void waitForSignInPage(Page site) {
        site.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign in")).waitFor();
    }

    void allow(Page site) {
        site.context().grantPermissions(List.of("notifications"));
        allowed.add(site);
    }

    void connect() {
        for (var site : allowed) {
            connected.computeIfAbsent(site, s -> {
                var phone = allowNotifications(s);
                phone.meanwhile(message -> arrivals.add(new Arrival(phone, message, clock.instant())));
                return phone;
            });
        }
    }

    List<FakePushService.Phone> pushPhones() {
        return List.copyOf(connected.values());
    }

    List<Arrival> arrivals(String title) {
        return arrivals.stream().filter(a -> a.message().title().equals(title)).toList();
    }

    record Arrival(FakePushService.Phone phone, FakePushService.Message message, Instant at) {}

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

    FakePushService.Phone allowNotifications(Page site) {
        var phone = FakePushService.shared().newPhone();
        var reply = AccountSteps.api(site, "PUT", "/api/phone",
                new Gson().fromJson(phone.subscription(), Map.class));
        if (reply.status() != 204) {
            throw new AssertionError("the phone was not stored: " + reply.status());
        }
        return phone;
    }

    Page of(String name) {
        var site = sites.get(name);
        if (site == null) {
            throw new IllegalStateException(name + " has no phone in this scenario");
        }
        return site;
    }

    Page latest() {
        return latest;
    }

    /** Server and every phone, those opened later too. */
    public void setTime(Instant instant) {
        clock.set(instant);
        contexts.forEach(c -> c.clock().setFixedTime(instant.toEpochMilli()));
    }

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
