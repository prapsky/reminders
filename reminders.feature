# BDD test cases for PRD.md (approved 2026-12-31, sign-in revised the same day)
#
# Every scenario has one type tag: @positive, @negative or @edge.
# @FR-1 to @FR-6 and @general point to the PRD section being tested.
# @real-phone: must be checked on a real phone.
# @load: must be checked with a load test.

Feature: Reminders
  A user can create, change and delete reminders,
  and gets a browser notification when each one is due.

  Background:
    Given the current time is "2027-01-10 08:00" in time zone "Asia/Jakarta"
    And "Ani" is signed in on a phone in time zone "Asia/Jakarta"
    And that phone allows notifications

  @FR-1
  Rule: Create a reminder

    @positive
    Scenario: Create a reminder with all fields
      When Ani creates a reminder:
        | title       | Pay rent           |
        | description | Transfer to owner  |
        | date        | 2027-01-11         |
        | time        | 09:00              |
      Then the reminder is saved with those values
      And "Pay rent" appears in Ani's list

    @positive
    Scenario: Create a reminder without a description
      When Ani creates a reminder "Pay rent" for "2027-01-11 09:00" without a description
      Then the reminder is saved
      And "Pay rent" appears in Ani's list

    @negative
    Scenario Outline: A required field is empty
      Given Ani has filled in a valid new reminder
      When Ani clears the <field> and saves
      Then no reminder is saved
      And the <field> is pointed out as missing

      Examples:
        | field |
        | title |
        | date  |
        | time  |

    @negative
    Scenario: The date and time are in the past
      When Ani creates a reminder "Pay rent" for "2027-01-10 07:59"
      Then no reminder is saved
      And Ani is told to choose a future time

    @negative
    Scenario: The date does not exist
      When a create request is sent for Ani with the date "2027-02-30"
      Then the request is rejected
      And no reminder is saved

    @negative
    Scenario: Saving fails
      Given Ani has filled in a valid new reminder
      And the server cannot save reminders
      When Ani saves
      Then Ani sees an error
      And the form still has everything Ani typed

    @edge
    Scenario: The title is only spaces
      When Ani creates a reminder with a title of 3 spaces
      Then no reminder is saved
      And the title is pointed out as missing

    @edge
    Scenario Outline: Title length limits
      When Ani creates a reminder with a title of <length> characters
      Then the result is "<result>"

      Examples:
        | length | result    |
        | 1      | saved     |
        | 100    | saved     |
        | 101    | not saved |

    @edge
    Scenario Outline: Description length limits
      When Ani creates a reminder with a description of <length> characters
      Then the result is "<result>"

      Examples:
        | length | result    |
        | 1000   | saved     |
        | 1001   | not saved |

    @edge
    Scenario Outline: The time is close to now
      When Ani creates a reminder "Pay rent" for "<due>"
      Then the result is "<result>"

      Examples:
        | due              | result    |
        | 2027-01-10 08:00 | not saved |
        | 2027-01-10 08:01 | saved     |

    @edge
    Scenario: A leap day is a valid date
      When Ani creates a reminder "Leap day" for "2028-02-29 09:00"
      Then the reminder is saved

    @edge
    Scenario: Text that looks like code is shown as plain text
      When Ani creates a reminder with the title "<b>Rent</b> 🏠"
      Then the list shows the title exactly as "<b>Rent</b> 🏠"

  @FR-2
  Rule: Change a reminder

    Background:
      Given Ani has a reminder "Pay rent" with description "Transfer to owner" for "2027-01-11 09:00"

    @positive
    Scenario: The form opens with the current values
      When Ani opens "Pay rent" to change it
      Then the form shows its current title, description, date and time

    @positive
    Scenario Outline: Change one field
      When Ani changes the <field> of "Pay rent" to "<value>" and saves
      Then the <field> is saved as "<value>"
      And the other fields stay the same

      Examples:
        | field       | value      |
        | title       | Pay bills  |
        | description | Use bank A |
        | date        | 2027-01-12 |
        | time        | 10:30      |

    @positive
    Scenario: Changing the time moves the notification
      Given Ani has changed "Pay rent" to "2027-01-11 10:00"
      When the time becomes "2027-01-11 09:01"
      Then no notification has been sent for "Pay rent"
      When the time becomes "2027-01-11 10:01"
      Then exactly 1 notification has been sent for "Pay rent"

    @negative
    Scenario Outline: The new value is not valid
      When Ani changes the <field> of "Pay rent" to "<value>" and saves
      Then the change is not saved
      And "Pay rent" keeps its old values

      Examples:
        | field | value      |
        | title |            |
        | date  |            |
        | time  |            |
        | date  | 2027-01-09 |

    @negative
    Scenario: Cancel a change
      Given Ani has typed a new title for "Pay rent"
      When Ani cancels
      Then "Pay rent" keeps its old values

    @edge
    Scenario: A past reminder notifies again after it gets a future time
      Given the time is now "2027-01-11 09:05"
      And "Pay rent" has already sent its notification
      When Ani changes "Pay rent" to "2027-01-12 09:00" and saves
      And the time becomes "2027-01-12 09:01"
      Then 1 new notification has been sent for "Pay rent"

    @edge
    Scenario: A past reminder cannot be saved without a new future time
      Given the time is now "2027-01-11 09:05"
      When Ani changes only the title of "Pay rent" and saves
      Then the change is not saved
      And Ani is told to choose a future time

  @FR-3
  Rule: Delete a reminder

    Background:
      Given Ani has a reminder "Pay rent" for "2027-01-11 09:00"

    @positive
    Scenario: Delete after confirming
      When Ani deletes "Pay rent" and confirms
      Then "Pay rent" is no longer in Ani's list

    @positive
    Scenario: A deleted reminder never notifies
      Given Ani has deleted "Pay rent"
      When the time becomes "2027-01-11 09:01"
      Then no notification has been sent for "Pay rent"

    @negative
    Scenario: Do not confirm the deletion
      When Ani chooses to delete "Pay rent" but does not confirm
      Then "Pay rent" is still in Ani's list

    @edge
    Scenario: Delete a past reminder
      Given the time is now "2027-01-11 09:05"
      When Ani deletes "Pay rent" and confirms
      Then "Pay rent" is no longer in Ani's list

    @edge
    Scenario: Delete one of two reminders with the same title and time
      Given Ani has another reminder "Pay rent" for "2027-01-11 09:00"
      When Ani deletes one of them and confirms
      Then exactly 1 reminder "Pay rent" is in Ani's list

  @FR-4
  Rule: See the list of reminders

    @positive
    Scenario: The earliest reminder comes first
      Given Ani has these reminders, created in this order:
        | title    | due              |
        | Dentist  | 2027-01-15 10:00 |
        | Pay rent | 2027-01-11 09:00 |
        | Call Mum | 2027-01-11 18:00 |
      When Ani opens the list
      Then the list shows, in this order:
        | title    | due              |
        | Pay rent | 2027-01-11 09:00 |
        | Call Mum | 2027-01-11 18:00 |
        | Dentist  | 2027-01-15 10:00 |

    @negative
    Scenario: Another user's reminders are not in the list
      Given another user "Budi" has a reminder "Budi's meeting"
      When Ani opens the list
      Then "Budi's meeting" is not shown

    @edge
    Scenario: There are no reminders
      Given Ani has no reminders
      When Ani opens the list
      Then Ani sees a short message and a way to create a reminder

    @edge
    Scenario: A due reminder stays in the list, marked as past
      Given Ani has a reminder "Pay rent" for "2027-01-11 09:00"
      And the time is now "2027-01-11 09:05"
      When Ani opens the list
      Then "Pay rent" is shown and marked as past

  @FR-5
  Rule: Notify when a reminder is due

    Background:
      Given Ani has a reminder "Pay rent" with description "Transfer to owner" for "2027-01-11 09:00"

    @positive
    Scenario: The notification is sent on time, once
      When the time becomes "2027-01-11 09:01"
      Then exactly 1 notification has been sent for "Pay rent"
      And it was sent between "2027-01-11 09:00" and "2027-01-11 09:01"
      And it shows the title "Pay rent" and the description "Transfer to owner"

    @positive @real-phone
    Scenario Outline: The notification arrives when the site is closed
      Given Ani uses <setup>
      And the site is closed
      When "Pay rent" is due
      Then the phone shows the notification for "Pay rent"

      Examples:
        | setup                                                        |
        | Chrome on Android                                            |
        | an iPhone with iOS 16.4 or later, opened from the Home Screen |

    @negative
    Scenario Outline: The phone cannot show notifications
      Given <reason>
      When Ani creates a reminder "Dentist" for "2027-01-15 10:00"
      Then the reminder is saved
      And Ani is warned that it will not notify

      Examples:
        | reason                                         |
        | Ani refused permission to send notifications   |
        | Ani's browser does not support notifications   |

    @negative
    Scenario: No notification before the due time
      When the time becomes "2027-01-11 08:59"
      Then no notification has been sent for "Pay rent"

    @edge
    Scenario: A reminder without a description
      Given Ani has a reminder "Dentist" without a description for "2027-01-15 10:00"
      When the time becomes "2027-01-15 10:01"
      Then the notification for "Dentist" shows only the title

    @edge
    Scenario: The user is signed in on two phones
      Given Ani is also signed in on a second phone that allows notifications
      When the time becomes "2027-01-11 09:01"
      Then each phone has been sent exactly 1 notification for "Pay rent"

    @edge
    Scenario: Two reminders are due at the same time
      Given Ani has a reminder "Call Mum" for "2027-01-11 09:00"
      When the time becomes "2027-01-11 09:01"
      Then exactly 1 notification has been sent for "Pay rent"
      And exactly 1 notification has been sent for "Call Mum"

    @edge @real-phone
    Scenario: The phone is offline at the due time
      Given Ani's phone is offline when "Pay rent" is due
      When the phone is back online
      Then the phone shows the notification for "Pay rent"

    @edge @real-phone
    Scenario: The site is open in Safari and not on the iPhone Home Screen
      Given Ani opens the site in Safari on an iPhone
      And the site has not been added to the Home Screen
      Then the site explains how to add it to the Home Screen to get notifications

    @edge
    Scenario: The due time follows the user's time zone
      Given "Citra" is signed in on a phone in time zone "Asia/Tokyo"
      And that phone allows notifications
      When Citra creates a reminder "Standup" for "2027-01-12 09:00"
      Then the notification for "Standup" is due at "2027-01-12 00:00" UTC

    @edge
    Scenario: A reminder keeps the same moment after the user changes time zone
      Given Ani's phone has moved to time zone "Asia/Tokyo"
      When Ani opens the list
      Then "Pay rent" is shown as due at "2027-01-11 11:00"
      And the notification for "Pay rent" is still due at "2027-01-11 02:00" UTC

  @FR-6
  Rule: Use an account with email and password

    @positive
    Scenario: Create an account
      Given "Dewi" has never used the site
      When Dewi creates an account with email "dewi@example.com" and a password of 8 characters
      Then an account is created for Dewi
      And Dewi is signed in and sees an empty list

    @positive
    Scenario: A returning user sees their reminders
      Given Ani has a reminder "Pay rent" for "2027-01-11 09:00"
      And Ani has signed out
      When Ani signs in with their email and password
      Then "Pay rent" appears in Ani's list

    @positive
    Scenario: Delete an account
      Given Ani has a reminder "Pay rent" for "2027-01-11 09:00"
      When Ani deletes their account
      Then Ani's account and reminders are permanently deleted
      When the time becomes "2027-01-11 09:01"
      Then no notification has been sent for "Pay rent"

    @negative
    Scenario Outline: An account needs a valid email and password
      Given "Dewi" has never used the site
      When Dewi tries to create an account with email "<email>" and password "<password>"
      Then no account is created
      And Dewi sees that the <field> is wrong

      Examples:
        | email            | password | field    |
        |                  | abcd1234 | email    |
        | dewi             | abcd1234 | email    |
        | dewi@example.com |          | password |
        | dewi@example.com | abcd123  | password |

    @negative
    Scenario Outline: An email address can have only one account
      Given "Dewi" has an account with email "dewi@example.com"
      When a visitor tries to create an account with email "<email>"
      Then no second account is created
      And the visitor is told to sign in instead

      Examples:
        | email            |
        | dewi@example.com |
        | Dewi@Example.com |

    @negative
    Scenario Outline: Sign in with a wrong email or password
      Given "Dewi" has an account and is signed out
      When Dewi signs in with <mistake>
      Then Dewi stays signed out and can try again
      And Dewi sees a message that does not say which of the two was wrong

      Examples:
        | mistake                      |
        | a wrong password             |
        | an email that has no account |

    @negative
    Scenario: Too many failed sign-ins
      Given "Dewi" has an account and is signed out
      When Dewi signs in with a wrong password too many times
      Then Dewi must wait before trying again

    @positive
    Scenario: Reset a forgotten password
      Given "Dewi" has an account and is signed in on another phone
      When Dewi asks for a password reset link
      And Dewi sets a new password with the link from the email
      Then Dewi can sign in with the new password
      And Dewi cannot sign in with the old password
      And Dewi is signed out on the other phone

    @negative
    Scenario Outline: A reset link that no longer works
      Given "Dewi" has a password reset link that <state>
      When Dewi tries to set a new password with the link
      Then the password is not changed
      And Dewi can ask for a new link

      Examples:
        | state                         |
        | was already used              |
        | was sent more than 1 hour ago |

    @negative
    Scenario: Ask for a reset link with an email that has no account
      When a visitor asks for a password reset link for an email that has no account
      Then no email is sent
      And the visitor sees the same message as for an email that has an account

    @negative
    Scenario Outline: A signed-out visitor cannot use reminders
      Given a visitor is not signed in
      When the visitor sends a request to <action>
      Then the server rejects the request

      Examples:
        | action               |
        | see the list         |
        | create a reminder    |
        | change a reminder    |
        | delete a reminder    |

    @negative
    Scenario Outline: A user cannot reach another user's reminder
      Given another user "Budi" has a reminder "Budi's meeting"
      When Ani sends a request to <action> "Budi's meeting"
      Then the server rejects the request
      And "Budi's meeting" is unchanged

      Examples:
        | action |
        | see    |
        | change |
        | delete |

    @edge
    Scenario: Signing out on one phone stops notifications on that phone only
      Given Ani is also signed in on a second phone that allows notifications
      And Ani has a reminder "Pay rent" for "2027-01-11 09:00"
      And Ani has signed out on the first phone
      When the time becomes "2027-01-11 09:01"
      Then the first phone has been sent no notification for "Pay rent"
      And the second phone has been sent exactly 1 notification for "Pay rent"

    @edge
    Scenario: Two users share one phone
      Given Ani has a reminder "Pay rent" for "2027-01-11 09:00"
      And Ani has signed out
      And "Budi" has signed in on the same phone
      When the time becomes "2027-01-11 09:01"
      Then that phone has been sent no notification for "Pay rent"

    @edge @real-phone
    Scenario: Sign in from the iPhone Home Screen
      Given "Dewi" has an account
      And Dewi opened the site from the iPhone Home Screen
      When Dewi signs in with their email and password
      Then Dewi is signed in and sees the list in the Home Screen site

  @general
  Rule: Keep reminders safe and send them on time for 10,000 users

    @positive
    Scenario: Reminders are still there after the site is reopened
      Given Ani has a reminder "Pay rent" for "2027-01-11 09:00"
      When Ani closes the site and opens it again
      Then "Pay rent" appears in Ani's list

    @positive @real-phone
    Scenario Outline: The site works in the supported browsers
      Given Ani opens the site in current <browser>
      Then Ani can create, change and delete a reminder
      And the page fits the phone screen without sideways scrolling

      Examples:
        | browser           |
        | Safari on iPhone  |
        | Chrome on Android |

    @edge @load
    Scenario: 10,000 reminders are due in the same minute
      Given 10,000 registered users each have 1 reminder for "2027-01-11 09:00"
      And each user is signed in on 1 phone that allows notifications
      When the time becomes "2027-01-11 09:01"
      Then exactly 10,000 notifications have been sent
      And each reminder was sent exactly once
