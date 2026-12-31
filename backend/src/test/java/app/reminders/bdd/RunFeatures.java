package app.reminders.bdd;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectFile;

import ch.qos.logback.classic.Level;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import ch.qos.logback.classic.Level;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs reminders.feature from backend/: {@code ./mvnw -q test-compile exec:java@features}.
 * Options: -Dtags=, -Dscenario= (regex on the name), -Dsteps (print every step), -Dexclude=, -Dfeatures=.
 */
public class RunFeatures {
    static final String LEFT_OUT = "not @real-phone and not @load";

    public static void main(String[] args) throws IOException {
        requireBuiltSite();
        if (System.getProperty("logging.level.root") == null) {
            System.setProperty("logging.level.root", "warn"); // keep the result readable
        }
        // PostgreSQL starts before Spring applies that level
        if (LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) instanceof ch.qos.logback.classic.Logger root) {
            root.setLevel(Level.toLevel(System.getProperty("logging.level.root")));
        }
        Path features = Path.of(System.getProperty("features", "../reminders.feature"));
        String tags = System.getProperty("exclude", LEFT_OUT);
        if (System.getProperty("tags") != null) {
            tags = "(" + System.getProperty("tags") + ") and (" + tags + ")";
        }
        var request = LauncherDiscoveryRequestBuilder.request()
                .selectors(selectFile(features.toFile()))
                .configurationParameter("cucumber.glue", RunFeatures.class.getPackageName())
                .configurationParameter("cucumber.plugin",
                        Summary.class.getName() + (System.getProperty("steps") == null ? "" : ",pretty"))
                .configurationParameter("cucumber.filter.tags", tags)
                // one database and one clock: never at the same time
                .configurationParameter("cucumber.execution.parallel.enabled", "false")
                .configurationParameter("cucumber.publish.quiet", "true");
        if (System.getProperty("scenario") != null) {
            request.configurationParameter("cucumber.filter.name", System.getProperty("scenario"));
        }
        var junit = new SummaryGeneratingListener();
        try (var session = LauncherFactory.openSession()) {
            session.getLauncher().execute(request.build(), junit);
        } finally {
            Phones.close();
        }
        var summary = Summary.last;
        // failures outside a scenario (a broken feature file or filter) are not in the scenario counts
        var outside = junit.getSummary().getFailures();
        if (summary == null || summary.ran == 0) {
            outside.forEach(f -> f.getException().printStackTrace(System.out));
            System.out.println("No scenario ran.");
            System.exit(1);
        }
        summary.print();
        System.exit(summary.notPassed > 0 || !outside.isEmpty() ? 1 : 0);
    }

    /** Once, up front: without the site every page scenario would fail on its own. */
    private static void requireBuiltSite() throws IOException {
        Path built = Path.of("../frontend/dist/index.html");
        try (var inApp = RunFeatures.class.getResourceAsStream("/static/index.html")) {
            if (Files.exists(built) && inApp != null && Arrays.equals(inApp.readAllBytes(), Files.readAllBytes(built))) {
                return;
            }
        }
        System.out.println("The site is not built, or the app has an old copy of it. Run this, then run the features again:\n"
                + "  (cd ../frontend && npm ci && npm run build)");
        System.exit(2);
    }
}
