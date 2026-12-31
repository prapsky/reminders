package app.reminders.bdd;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Page;
import io.cucumber.java.en.Then;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Steps of runner-check/runner.feature only: they test the runner, not the product. */
public class RunnerCheckSteps {
    private final Phones phones;
    private final Clock serverClock;
    private Page page;

    public RunnerCheckSteps(Phones phones, Clock serverClock) {
        this.phones = phones;
        this.serverClock = serverClock;
    }

    @Then("runner: a phone in time zone {string} opens the site at phone size")
    public void opensTheSite(String zone) {
        page = phones.newPhone(ZoneId.of(zone)).newPage();
        page.navigate("/");
        assertThat(page.getByText("Server status: ok")).isVisible();
        assertThat(page.evaluate("[innerWidth, innerHeight].join('x')")).isEqualTo("390x844");
    }

    @Then("runner: the server and that phone show the time {string} in {string}")
    public void showTheTime(String time, String zone) {
        var expected = LocalDateTime.parse(time, ClockSteps.TIME).atZone(ZoneId.of(zone)).toInstant();
        assertThat(serverClock.instant()).isEqualTo(expected);
        assertThat(page.evaluate("new Date().toLocaleString('sv-SE').slice(0, 16)")).isEqualTo(time);
        assertThat(((Number) page.evaluate("Date.now()")).longValue()).isEqualTo(expected.toEpochMilli());
    }
}
