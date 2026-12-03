# How RadarCount works

The details behind the count, the speeds and the FIT file. For what the app
does and how to set it up, see the [README](../README.md).

## Power use

The extension is idle at boot. It only opens the radar, speed and heading
streams while a ride is recording, one of its data fields is on screen, or its
status screen is open, and closes them again afterwards.

## Counting

Each radar target is tracked individually across packets. A target counts as a
pass when it drops off the radar after coming within 9 m, which is where the
rear beam loses a car as it draws level with your back wheel and the same
distance mybiketraffic.com uses (6 m and 12 m with the Strict and Relaxed
sensitivity settings). A car that got no closer than that has not passed: it
stopped in a queue behind you, settled in to follow, turned off, or was lost
because you turned.

A car that has come within 9 m is counted once it has been missing for 0.7 s,
since the radar cannot see a car alongside you. It lingers as a ghost for
1.8 s so a range that reappears right where it vanished (a radar dropout)
re-attaches without counting again. After that a new range starts a new track,
even if the radar stream itself paused. A long vehicle's reading wobbles
between the 3 m and 6 m bins as its body goes by, so within half a second the
ghost also takes back a range one bin farther out; after a longer gap that is
the next car in the queue. A target farther out that vanishes waits the full
1.8 s, because there a dropout and a pass look alike, and one-packet blips far
out are ignored.

Two kinds of target are deliberately not counted:

- **Followers.** A car that sits behind you at your speed disappears from the
  radar without passing, because the radar only reports targets that are
  closing. A track has to have looked like a pass at some point: the radar
  flagged it as approaching fast, it was closing at 2.5 m/s (about 5.5 mph)
  or more when last seen, or it came alongside (within 9 m).
- **Turns.** Using your heading, a car that was behind you before you turned
  off a road and vanishes as you turn is taken to have gone straight on, and a
  brief target first seen within 30 m just after a turn is a car crossing the
  radar cone on the road you left. A corner counts as one turn. A car on the
  new road that appears mid-turn and passes you is counted normally, and so is
  one that follows you round the corner and then passes.

The ride count resets when a ride starts recording, and does not advance
while the ride is paused (including auto-pause), because nothing is written
to the FIT file then and the site would never see those cars.

## Vehicle speed

The Karoo SDK does not expose radar target speed, so speeds are estimated
from how fast the range shrinks: over its first two seconds on the radar from
the first range to the latest, then as a least-squares slope over the last 3
seconds of samples. The estimate freezes once the car is inside 10 m, because
the last few samples before a pass are the noisiest, so the recorded passing
speed is the approach speed.

Treat them as ballpark figures: a car reads `--` for its first second on the
radar (a 0 in the FIT file, which mybiketraffic.com shows as your speed), and
a car still accelerating toward you reads a little low.

## Why the device and mybiketraffic.com can disagree

The site counts cars from the file with the same simple rule the Garmin app
uses: any run of radar readings that ends under 10 m is a car. RadarCount is
stricter, so the two can differ by a car or two on a ride:

- A follower, or another rider on your wheel, that got within 10 m before
  dropping off is a car to the site but not to RadarCount.
- Two cars that overlap on the radar share one range in the file; RadarCount
  writes a marker so the site still sees both, but a car that only ever
  appeared as the second target can be merged.
- Cars that pass while the ride is paused are counted by neither.

In side-by-side recordings the device count has matched a head count where
the Garmin app's did not, so treat the device number as the better one.

## FIT recording

Written at 1 Hz while a ride is recording.

| # | Field | Message | Type | Value |
|:-:|-------|:-------:|:----:|-------|
| 0 | `radar_ranges` | record | sint16 | Range to the nearest vehicle RadarCount is following, in metres. `-1` while the radar is disconnected. |
| 1 | `radar_speeds` | record | uint8 | Estimated closing speed of the nearest vehicle in m/s. `255` while the radar is disconnected. |
| 2 | `radar_current` | record | uint16 | Running count of vehicles passed so far |
| 3 | `radar_total` | session | uint16 | Total vehicles passed for the ride |
| 5 | `passing_speed` | record | uint8 | Relative speed of the nearest vehicle in your units |
| 6 | `passing_speedabs` | record | uint8 | Absolute speed of the nearest vehicle in your units |
| 7 | `radar_threat_level` | record | enum | Karoo threat level 0-3 |
| 8 | `radar_vehicle_count` | record | uint8 | Vehicles currently detected |
| 9 | `radar_nearest_distance` | record | uint16 | Nearest vehicle in metres (omitted when none) |
| 10-12 | `radar_range_2` .. `radar_range_4` | record | uint16 | Ranges of the next three targets, when present |

`radar_ranges` comes from the cars RadarCount is following, with a counted
car's echo left out and short radar gaps bridged, so one car is never split
into two on the site. Fields 7 to 12 record the raw radar packet for
diagnosis.

mybiketraffic.com identifies a car as a run of consecutive non-zero
`radar_ranges` records that ends below 10 m and is followed by a 0. Because
the Karoo SDK only allows one value per field, the writer makes sure every
counted pass produces exactly one such run:

- A car counted while its run is still open and already inside 10 m gets a
  single 0 on that record, even if the next car is already the nearest target.
- A car whose run already closed below 10 m before the count arrived needs
  nothing; the site has it.
- A car that dropped off the radar farther out gets the Garmin marker: one
  record at 3 m, then one at 0.

(An experiment confirmed the Karoo keeps only the last value when several are
written to one field, so true arrays are not possible.)

Two differences from the Garmin file, both imposed by the Karoo SDK:

- `radar_ranges` and `radar_speeds` hold a single value (the nearest target)
  instead of an 8-element array, because the SDK cannot write arrays.
- `radar_lap` (field 4, lap message) is not written, because the SDK has no
  lap-message API.

## Release signing

Releases built by GitHub Actions are signed with a permanent keystore held in
the repository secrets `SIGNING_KEYSTORE_B64` (the `.jks` file, base64) and
`SIGNING_STORE_PASSWORD`, so each release installs over the previous one. A
stable release fails if the secrets are missing or the tag does not match the
app's version. A build without the secrets is signed with a throwaway debug
key and must be installed after uninstalling the old version.
