# Tests the test runner, not the product:
# ./mvnw -q test-compile exec:java@features -Dfeatures=src/test/resources/runner-check/runner.feature
Feature: The test runner

  Scenario: Server and phone follow the set time
    Given the current time is "2027-01-10 08:00" in time zone "Asia/Jakarta"
    Then runner: a phone in time zone "Asia/Tokyo" opens the site at phone size
    And runner: the server and that phone show the time "2027-01-10 10:00" in "Asia/Tokyo"
    When the time becomes "2027-01-10 09:30"
    Then runner: the server and that phone show the time "2027-01-10 11:30" in "Asia/Tokyo"
