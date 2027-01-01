# Load test result: 10,000 reminders due in the same minute

- Date: 2027-01-01
- Commits tested: `15ae8b5` (runs 1 and 2), `1853ecd` (run 3, after the sender was restructured)
- Computer: 8 processor cores, 8 GB memory. A local copy of the site also ran on it, mostly idle.
- Command: `sh load-test/run.sh`. Every run ended with exit code 0.

## Run 1

1-minute load average before the command (`sysctl -n vm.loadavg`, it then builds the jar): 4.56

```
10000 phones, one reminder each, due at 2027-01-01T03:51:00Z; the push service answers after 200 ms; load 6,4
messages arrived        10000
phones reached          10000 of 10000
phones reached twice+   0
phones missed           0
first after due         1,9 s
last after due          33,4 s (limit 60 s)
still to send at stop   0
load at the end         6,8
PASS
```

## Run 2

1-minute load average before the command (`sysctl -n vm.loadavg`, it then builds the jar): 4.53

```
10000 phones, one reminder each, due at 2027-01-01T03:52:48Z; the push service answers after 200 ms; load 6,2
messages arrived        10000
phones reached          10000 of 10000
phones reached twice+   0
phones missed           0
first after due         2,2 s
last after due          33,6 s (limit 60 s)
still to send at stop   0
load at the end         8,4
PASS
```

## Run 3

1-minute load average before the command: 3.50

```
messages arrived        10000
phones reached          10000 of 10000
phones reached twice+   0
phones missed           0
first after due         1,8 s
last after due          30,8 s (limit 60 s)
still to send at stop   0
load at the end         8,1
PASS
```

It does not prove that phones show the notifications in time: the push service is a fake on this laptop, with one host, no internet delay, limits or refusals, one phone and one reminder per user, no one using the site and no older data (see `README.md`).
