# Tests the test runner, not the product:
# ./mvnw -q test-compile exec:java@features -Dfeatures=src/test/resources/runner-check/runner.feature
Feature: The test runner

  Scenario: Server and phone follow the set time
    Given the current time is "2027-01-10 08:00" in time zone "Asia/Jakarta"
    Then runner: a phone in time zone "Asia/Tokyo" opens the site at phone size
    And runner: the server and that phone show the time "2027-01-10 10:00" in "Asia/Tokyo"
    When the time becomes "2027-01-10 09:30"
    Then runner: the server and that phone show the time "2027-01-10 11:30" in "Asia/Tokyo"

  Scenario: The time becomes waits for the sender, and a missing send is seen
    Given the current time is "2027-01-10 08:00" in time zone "Asia/Jakarta"
    And "Ani" is signed in on a phone in time zone "Asia/Jakarta"
    And runner: that phone has a subscription on the fake push service
    And Ani has a reminder "Pay rent" for "2027-01-11 09:00"
    When the time becomes "2027-01-11 08:59"
    Then runner: the fake push service has been sent 0 notifications for that phone
    When the time becomes "2027-01-11 09:00"
    Then runner: the fake push service has been sent 1 notification for that phone
