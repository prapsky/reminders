package app.reminders.bdd;

import io.cucumber.gherkin.GherkinParser;
import io.cucumber.messages.types.Pickle;
import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.EventPublisher;
import io.cucumber.plugin.event.Status;
import io.cucumber.plugin.event.TestCase;
import io.cucumber.plugin.event.TestCaseFinished;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The short result of a feature run. Undefined, pending and skipped are never counted as passed. */
public class Summary implements ConcurrentEventListener {
    static Summary last;
    int ran;
    int notPassed;

    private int passed;
    private int undefined;
    private final List<String> failed = new ArrayList<>();
    private final Set<String> ranLines = new HashSet<>();
    private URI feature;

    @Override
    public void setEventPublisher(EventPublisher publisher) {
        last = this;
        publisher.registerHandlerFor(TestCaseFinished.class, this::finished);
    }

    private void finished(TestCaseFinished event) {
        TestCase scenario = event.getTestCase();
        feature = scenario.getUri();
        ranLines.add(scenario.getName() + ":" + scenario.getLocation().getLine());
        ran++;
        Status status = event.getResult().getStatus();
        if (status == Status.PASSED) {
            passed++;
            return;
        }
        notPassed++;
        if (status == Status.UNDEFINED) {
            undefined++;
            return;
        }
        String name = scenario.getName() + " (line " + scenario.getLocation().getLine() + ")";
        failed.add(name);
        System.out.println("FAILED: " + name);
        if (event.getResult().getError() != null) {
            event.getResult().getError().printStackTrace(System.out);
        }
    }

    /** Called last, after everything has shut down, so that the output ends with it. */
    void print() {
        System.out.println();
        failed.forEach(name -> System.out.println("failed: " + name));
        System.out.printf("Scenarios: %d run, %d passed, %d failed, %d undefined%n",
                ran, passed, failed.size(), undefined);
        for (String tag : List.of("@real-phone", "@load")) {
            var left = leftOut(tag);
            System.out.println("Left out, " + tag + " (" + left.size() + " not run):");
            left.forEach(name -> System.out.println("  " + name));
        }
    }

    /** Scenarios with this tag that did not run, each outline once. */
    private Set<String> leftOut(String tag) {
        try (var envelopes = GherkinParser.builder().build().parse(Path.of(feature))) {
            var names = new LinkedHashSet<String>();
            envelopes.flatMap(e -> e.getPickle().stream())
                    .filter(p -> p.getTags().stream().anyMatch(t -> t.getName().equals(tag)))
                    .filter(p -> !ranLines.contains(p.getName() + ":" + p.getLocation().orElseThrow().getLine()))
                    .map(Pickle::getName)
                    .forEach(names::add);
            return names;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
