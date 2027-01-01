package app.reminders.bdd;

import app.reminders.Sender;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class ClockSteps {
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Phones phones;

    private final Sender sender;

    public ClockSteps(Phones phones, Sender sender) {
        this.sender = sender;
        this.phones = phones;
    }

    @Given("the current time is {string} in time zone {string}")
    public void theCurrentTimeIs(String time, String zone) {
        phones.zone(ZoneId.of(zone));
        theTimeIs(time);
    }

    @Given("the time is now {string}")
    public void theTimeIs(String time) {
        phones.setTime(LocalDateTime.parse(time, TIME).atZone(phones.zone()).toInstant());
    }

    /**
     * Moves the clock and sends what is then due. Returns when the fake push service has answered every send, so a
     * step after this one can also say that nothing was sent.
     */
    @When("the time becomes {string}")
    public void theTimeBecomes(String time) {
        theTimeIs(time);
        phones.connect();
        sender.sendDue();
    }
}
