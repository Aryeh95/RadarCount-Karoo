<p align="center">
  <img src="store/icon.png" width="112" alt="RadarCount icon">
</p>

<h1 align="center">RadarCount for Karoo</h1>

<p align="center">
  Counts the cars that pass you, using your rear radar, on a Hammerhead Karoo.<br>
  Its ride files carry the same radar data as the Garmin app's, ready to upload to <a href="https://www.mybiketraffic.com/rides/import">mybiketraffic.com</a>.
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/github/v/release/Aryeh95/RadarCount-Karoo?label=download&color=0f7c80" alt="Latest release"></a>
  <a href="../../releases"><img src="https://img.shields.io/github/downloads/Aryeh95/RadarCount-Karoo/total?color=0f7c80" alt="Total downloads"></a>
  <img src="https://img.shields.io/badge/Karoo-2%20%7C%203-0f7c80" alt="Karoo 2 and Karoo 3">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-0f7c80" alt="MIT license"></a>
</p>

<p align="center">
  <img src="store/screenshot-fields.png" width="250" alt="RadarCount data fields on a Karoo ride page">
  &nbsp;
  <img src="docs/screenshots/smart-radar.png" width="250" alt="Smart Radar with two vehicles behind and a high threat badge">
  &nbsp;
  <img src="docs/screenshots/report.png" width="250" alt="Sample ride report with traffic and speed statistics">
</p>

## What it does

- **Counts vehicles that pass you** on a ride, and the rate per hour.
- **Shows the nearest vehicle's speed and distance** as it comes up behind you, and can
  keep a passed car's speed on screen for a few seconds.
- **Writes the same FIT fields as the Garmin
  [My Bike Radar Traffic](https://github.com/kartoone/mybiketraffic) app,**
  so when you upload a ride's FIT file to mybiketraffic.com it maps every
  pass. RadarCount doesn't upload anything itself.
- **Ignores what isn't a pass:** cars that sit behind you, cars that turn off,
  and cross traffic after you turn.

It works on the Karoo 2 and Karoo 3 with any ANT+ rear radar the Karoo pairs
with. No alerts, no sounds, no network access.

On real rides the count stays within a car or two of mybiketraffic.com's:
47 against 48 on a quiet 2Â½-hour ride, 209 against 213 on a busy one.

## Install

1. Download the latest APK from [Releases](../../releases/latest).
2. Install it with `adb install radarcount-karoo-<version>.apk`, or share it
   to the Hammerhead companion app.
3. Pair your radar on the Karoo as usual, then add RadarCount's fields to a
   ride page.

The Karoo warns that a sideloaded extension is "not verified by Hammerhead";
that is expected. After the first install the Karoo offers new versions
itself, and updates keep your settings and field placements.

RadarCount is on its way into Hammerhead's Extension Library, which will make
step 2 a tap on the Karoo.

## Data fields

Add any of these to a ride page from the Karoo's field picker, under
**RadarCount**.

| Field | Shows |
|-------|-------|
| **Radar** | Everything in one field. With the road clear: the pass count, large. With a car on the radar: its speed and distance large, with the count beside them. |
| **Vehicles** | Cars that have passed you this ride. |
| **Vehicles per Hour** | Passes per hour of riding, paused time left out. Shows `--` for the first ten minutes. |
| **Vehicle Speed** | The nearest car's speed: its road speed, or how fast it is closing on you. |
| **Vehicle Distance** | How far back the nearest car is. |
| **Traffic Summary** | Passes in the last five riding minutes, passes per mile or km, and time and distance since the last pass. Density appears after 100 m. |

The fields are drawn to look like the Karoo's own, in its font and sizes, and
follow the field alignment and the device's light or dark theme. Long names
stay on one line, and digits shrink to fit narrow fields. Smart Radar keeps the count visible with
`RADAR OFFLINE` on disconnect. Traffic Summary marks its five-minute window
offline. Classic and the individual fields show `NO RADAR`.

### Smart Radar

New installs start with Smart Radar, animations and a five-second speed report.
Upgrades with saved classic settings keep the classic layout. You can change
layouts under **Fields â†’ Radar**. Switch off **Smart radar
layout** to use the original controls. Turn off **Animate transitions** to keep
the same three layouts and swap them instantly.

The count moves up when a car appears. A confirmed pass with a measured speed
shows a grey report. A new target interrupts it, even before a speed is
available. Another confirmed pass replaces the report and restarts its timer.
The count returns to the center when a vehicle turns away or the report ends.
During manual and automatic pauses, Smart Radar stays on the large count.
Tracking continues so the current vehicle appears when recording resumes.
Ordinary number changes never animate. The picker cycles through sample data.
In **Fields â†’ Radar**, tap **Next** to pause and step through the preview.
The **Show count behind (2+)** badge appears for two or more vehicles.
With **Color by threat** on, the badge is amber at
levels 1â€“2 and red at level 3. Turning color off keeps a monochrome badge.
The clear-road footer shows `-- / HOUR` until ten minutes of recording time.

### Speed after a pass

A car's live speed disappears as it draws level with you, because the radar
can no longer see it. The Vehicle Speed and Radar fields can keep the speed
of the car that just passed on screen for 3, 5 or 10 seconds, in grey and
marked `PASSED` so it is never mistaken for a live reading. The next car's
measured speed replaces it at once. Like every speed here, it is a ballpark
figure: the Karoo doesn't share the radar's own speed reading, so RadarCount
estimates it from how fast the distance shrinks.

## Settings

Open RadarCount on the Karoo and choose a tab.

- **Status** shows the radar connection and current count. You can reset the count here.
- **Report** opens on the current recording or the latest saved ride. Tap the left arrow for an older ride or the right arrow for a newer one. Tap the title or date between the arrows to open **Recent rides** and select a report by date, distance or pass count. Back returns to the report you were viewing. The Karoo keeps 20 completed reports, most recent first, in addition to the live ride. When no ride is available, tap **Preview sample report**.
- **Fields** lets you preview and customize individual ride fields.
- **Setup** controls units, colors, sensitivity and the automatic count reset.

The report uses the local ride start date. Recording time, the hourly rate and the
busiest rolling ten minutes exclude pauses. The busiest window appears after ten
recorded minutes and counts all passes. Average, 85th percentile (nearest rank)
and fastest road speed use only measured passes. Ride statistics start from zero
even when you keep a running count. A discarded ride can take a history slot,
but sessions under a minute with no passes and less than 100 m of recorded
distance are ignored.
Older reports omit statistics that were unavailable when the ride was recorded.

<p align="center">
  <img src="docs/screenshots/fields.png" width="250" alt="Fields tab with a card for each data field">
  &nbsp;
  <img src="docs/screenshots/field-icon.png" width="250" alt="Vehicles preview with separate Header and Icon switches">
</p>

| Setup tab | Options |
|-----------|---------|
| Units | Profile follows the Karoo profile by default. Choose Metric or Imperial to override it. |
| Field colours | Device follows the Karoo theme by default. Choose Light or Dark to override it. |
| Count sensitivity | Strict, Normal (default) or Relaxed: a car counts once it comes within 6, 9 or 12 m of you before it leaves the radar. Normal matches mybiketraffic.com. |
| Reset count on ride start | On by default. Off keeps a running total across rides. |

Tap a card on the **Fields** tab to see a live preview of that field, drawn at
the size it last had on your ride page, together with its settings:

| Field | Settings |
|-------|----------|
| Smart Radar | Icon, units, speed mode and label, count behind, threat colors, animation and pass duration. |
| Classic Radar | Clear and approaching layouts, header, icon, count badge, captions, unit placement, speed mode and pass duration. |
| Vehicles and Vehicles per Hour | Header and icon. |
| Vehicle Speed | Header, icon, units, speed mode and label, and pass duration. |
| Vehicle Distance | Header, icon and units. |
| Traffic Summary | Preview only. |

**Header and Icon** — Turn off **Icon** to keep the field name by itself.
Turn off **Header** to give the value the whole field. This hides the icon
switch and remembers its setting. Smart Radar always offers **Icon** because
it also draws a car beside the count. Smart and Classic share the Radar icon
setting. If you disabled Data icons in an earlier beta, all five fields start
with icons off. You can enable them one at a time.

**Show units** — Smart Radar, Vehicle Speed and Vehicle Distance each have a
separate switch, on by default. Hiding units keeps the conversion selected in
Setup. Smart Radar keeps the PASSED label and the hourly rate.

**Show speed type** — Vehicle Speed shows SPEED and Smart Radar shows MPH or
KPH by default. Enable this option separately in each field to add VEHICLE or
RELATIVE. Smart Radar shortens RELATIVE to REL when space is tight. Fields
already set to Relative speed on upgrade keep the cue unless you disabled it.

## Why mybiketraffic.com's count can differ

The site counts any run of radar readings that ends within 10 m as a car.
RadarCount is stricter: a car that sat on your wheel, or another rider
behind you, counts on the site but not on the Karoo. Cars that pass while the
ride is paused count on neither. Side-by-side checks against a head count
favoured the Karoo's number.

The counting rules, the speed estimate and every FIT field are described in
[How RadarCount works](docs/how-it-works.md).

## Privacy

RadarCount has no network access and no accounts. It reads the radar, your
speed and the ride state from the Karoo and writes radar fields into the
ride's FIT file on the device. Nothing leaves the Karoo unless you upload the
ride yourself. The Karoo checks the update manifest on GitHub to offer new
versions; RadarCount itself sends nothing.

## Feedback and support

Bugs, ideas and rides that counted wrong are welcome as
[issues](../../issues). The ride's FIT file plus what you saw on the road
makes the most useful report.

## Build

The Karoo SDK (karoo-ext) is published on GitHub Packages, which needs a
login even for public packages. Any GitHub account works: make a classic
token that can `read:packages` and give Gradle both, as `USERNAME`/`TOKEN`
environment variables or in `~/.gradle/gradle.properties`:

```
gpr.user=<github login>
gpr.key=<token>
```

Then, with JDK 17 and the Android SDK (Android Studio brings both):

```
./gradlew testDebugUnitTest assembleRelease
```

The APK lands in `app/build/outputs/apk/release/` as
`radarcount-karoo-<version>.apk`. Release signing is described in
[How RadarCount works](docs/how-it-works.md#release-signing).

The Extension Library reads
`https://raw.githubusercontent.com/Aryeh95/RadarCount-Karoo/main/manifest.json`,
which a CI check keeps in step with each release.

## Credits and license

Built on the radar and Karoo plumbing of [eiRadar](https://github.com/yrkan/eiradar)
by yrkan, and on the FIT field layout of
[My Bike Radar Traffic](https://github.com/kartoone/mybiketraffic) by Brian Toone.

RadarCount is an independent project, not affiliated with or endorsed by
Hammerhead, SRAM or MyBikeTraffic; their names are used only to describe
compatibility.

MIT license, see [LICENSE](LICENSE).
