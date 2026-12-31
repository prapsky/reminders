package app.reminders.bdd;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import io.cucumber.java.After;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;

/**
 * The phones of one scenario, and its time. Steps take this class in their constructor. A phone is a fresh
 * browser context in the installed Google Chrome: own cookies, phone size, own time zone.
 */
public class Phones {
    private static Playwright playwright;
    private static Browser browser;

    private final TestClock clock;
    private final Environment environment;
    private final List<BrowserContext> contexts = new ArrayList<>();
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
                .setTimezoneId(phoneZone.getId()));
        context.clock().setFixedTime(clock.millis()); // Date stands still like the server, timers still run
        contexts.add(context);
        return context;
    }

    /** Server and every phone, those opened later too. */
    public void setTime(Instant instant) {
        clock.set(instant);
        contexts.forEach(c -> c.clock().setFixedTime(instant.toEpochMilli()));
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
