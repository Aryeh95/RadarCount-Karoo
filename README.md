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
  <img src="store/screenshot-settings-radar-previews.png" width="250" alt="The Radar field with no vehicle, a vehicle approaching, and after a pass">
  &nbsp;
  <img src="store/screenshot-settings-vehicle-speed.png" width="250" alt="Vehicle Speed field, live and holding a passed car's speed">
</p>

## What it does

- **Counts every car that passes you** on a ride, and the rate per hour.
- **Shows each car's speed and distance** as it comes up behind you, and can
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
47 against 48 on a quiet 2½-hour ride, 209 against 213 on a busy one.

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
layouts under **Fields → Radar**. Switch off **Smart radar
layout** to use the original controls. Turn off **Animate transitions** to keep
the same three layouts and swap them instantly.

The count moves up when a car appears. A confirmed pass with a measured speed
shows a grey report. A new target interrupts it, even before a speed is
available. Another confirmed pass replaces the report and restarts its timer.
The count returns to the center when a vehicle turns away or the report ends.
Ordinary number changes never animate. The picker cycles through sample data.
In **Fields → Radar**, tap **Next** to pause and step through the preview.
The **Show count behind (2+)** badge appears for two or more vehicles.
With **Color by threat** on, the badge is amber at
levels 1–2 and red at level 3. Turning color off keeps a monochrome badge.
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

Open the RadarCount app on the Karoo. **Status** shows the radar's state and
the count, with a reset button. **Report** shows recording statistics during a ride
and stores the latest session locally when recording ends. This can include
a discarded ride. The date is the local start date. Recording time, the hourly
rate and the busiest rolling ten minutes exclude pauses. The busiest window
appears after ten recorded minutes and counts all passes. Average, 85th
percentile (nearest rank) and fastest road speed use only measured passes.
Older summaries omit statistics that were not recorded. **Setup** has the app-wide settings. **Fields** has a card per data field.
Ride statistics always start from zero even if you keep a running count.

<p align="center">
  <img src="store/screenshot-settings-fields.png" width="250" alt="The Field tab, with a card per data field">
  &nbsp;
  <img src="store/screenshot-settings-radar.png" width="250" alt="Settings for the Radar field">
</p>

| Setup tab | Options |
|-----------|---------|
| Units | Karoo profile (default), metric or imperial |
| Field colours | Match the device (default), light or dark |
| Count sensitivity | Strict, Normal (default) or Relaxed: a car counts once it comes within 6, 9 or 12 m of you before it leaves the radar. Normal matches mybiketraffic.com. |
| Reset count when a ride starts | On by default. Off keeps a running total across rides. |

Tap a card on the **Fields** tab to see a live preview of that field, drawn at
the size it last had on your ride page, together with its settings:

| Field | Settings |
|-------|----------|
| Radar | Absolute or relative speed; what it shows with the road clear and with a car on the radar; the small count; the header; the captions, or units after the digits; speed after a pass. |
| Vehicle Speed | Choose absolute or relative speed, show the header or units, and set how long to show a passed vehicle’s speed. |
| Vehicle Distance | Show the header or units independently. |
| Vehicles, Vehicles per Hour | The header. |

Each field with an icon has its own **Icon** switch in **Fields**. Radar shares one switch between Smart and Classic layouts. If an icon only appears in the header, switching off the header hides the control and remembers your choice. Upgrading from a beta with Data icons off starts all five switches off.

**Show units** defaults to on and can be set independently in Smart Radar, Vehicle Speed and Vehicle Distance. Turning it off hides speed and distance units without changing the conversion selected in Setup. Smart Radar keeps the PASSED label and the hourly rate. The classic layout and ride report are unaffected.

**Show speed type** starts off on new installs. On upgrade, a field with saved Relative speed keeps its speed type visible unless you already switched it off. Vehicle Speed shows SPEED and Smart Radar shows MPH or KPH. Enable it separately in each field to prefix the label with VEHICLE or RELATIVE. Smart Radar shortens RELATIVE to REL when the full caption would need smaller text. With units hidden, Smart Radar shows just the selected type if enabled.

Turning a header off gives the value the whole field.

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
