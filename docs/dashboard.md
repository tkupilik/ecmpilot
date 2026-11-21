# Dashboard and Android Auto

Open **Dashboard** in the Home menu. The display has three fixed tabs:
**Overview**, **Consumption**, and **HVAC**. Overview has one configurable page
with up to ten values (five columns by two rows on a wide display). Select values,
change their order with **Up / Down**, and adjust number and small-text sizes.
Existing first-page selections migrate to the new layout; the second page is
retired. The phone preview uses the same renderer as Android Auto. These display
settings are saved on the phone.

Available values include the main INFO CAN vehicle status, instantaneous and
trip-average consumption, and the usable HSCAN/OBD observations. The unsupported
compressor current and default-like coolant readings are excluded from dashboard
selection. Missing values show `-`. Values retain their own ages and
dim after five minutes or when GW disconnects. Power and current direction are
not inferred from unsigned measurements.

Overview values and their short accent marks use lavender for energy/consumption,
mint green for temperatures and light blue for other readings. Titles and units
stay muted; stale readings and their accent marks turn grey.

## Consumption

Consumption has three views: **Trip**, **Distance**, and **History**.
Trip starts with an Android Auto projection session and ends when projection
disconnects. Distance summarizes the last **100 / 200 km**; History uses
the same distance selection for a single net-consumption curve. With no earlier
history, the distance axis starts at zero and fills to the right. Once full,
it becomes a moving window. The plotted curve uses a trailing, distance-weighted
**10 km** average, recomputed at every stored energy/distance point. Earlier
points outside the selected zoom still contribute to the smoothing window.
The green/cyan line and gradient fill are display-only; raw bins, total energy,
summary averages and the range calculation are not smoothed.

GW extends the `0x3A8` energy counters into wide accumulated totals. The phone
uses differences between coherent totals and the original 0.1 km INFO odometer;
it no longer samples instantaneous consumption or uses the six vehicle history
slots for this chart. Energy at traffic lights stays in the current distance
bin. Charging and explicitly parked activity are excluded from driving history.
Trip includes stationary activity while AA is connected, except actual charging.

Trip and Distance show **Used** (gross), **Recovered**, and **Net** energy.
The first CAN counter is bidirectional net battery energy. Only this counter
uses a signed centered difference; the second and third monotonic counters use
their full modulo-128 range. Trip energy, all consumption averages and range use
Net. Untracked is omitted; these counters do not establish a separate motor/HVAC
split. See the GW
[energy meter](https://github.com/tkupilik/ecmpilot-gw/blob/master/docs/energy-meter.md).

The phone retains up to 6,000 energy/distance bins per gateway in SQLite.
GW always extends new counter samples from the previous usable sample, without
an age or inferred-power cutoff. The phone also preserves its previous sample
through cached polls and transport outages. Boot/meter changes and AA session
boundaries establish new recording baselines. Incomplete Trip recordings are marked. The old
instantaneous-consumption archive is retained separately and is not imported.
Demo data is isolated. No background vehicle wake is added.

Schema 3 preserves the pre-correction bins in `energy_bins_legacy_v2` and keeps
the original raw snapshot log. Existing distance summaries are reconstructed as
old gross minus recovered; this is a best-effort conversion and cannot repair
all historical rollover/reset ambiguities. New samples have `meter_version=2`;
older CSV rows retain version 1. Install the matching corrected GW firmware with
this app update so new totals use the first signed counter directly.

Estimated range is `remaining energy (kWh) * 100 / driving average` using a
fixed last-50-km window, independent of zoom. At least 5 km of measured, gap-free
distance and a positive average are required. Missing coverage produces no
estimate. No route, weather or HVAC prediction is inferred.

**Export energy log** saves phone-polled snapshots as CSV, including accumulated
totals, continuity/epoch, source ages, odometer, raw byte 4 and relative SOC.
It is not a full CAN capture: GW integrates incoming counter frames, while the
phone logs the latest snapshot on each poll. Byte 4 matches the whole-number
part of relative SOC in the reviewed captures; relative SOC uses 0.125% per raw
count. Neither is treated as another energy counter.

## HVAC

The main view follows the air path: **Intake -> Evaporator -> Heater -> Cabin**.
Intake contains upstream air temperature and **airflow (g/s)**. Evaporator shows
the actual probe reading and its target. Heater shows actual outlet **water**
temperature and the water target, not an invented supply-air temperature. Cabin
setpoints are omitted. Temperatures use one decimal place.

Compressor, HV heater, two-way/three-way valve controls and operating mode remain
unavailable until validated diagnostic inputs are connected. Temperatures alone
do not prove an equipment state. The old zero-current `0x56E` field and the
`0x5A2` default-like coolant/short-loop target are not used as measured HVAC data.
No new UDS requests are introduced. See the GW
[HVAC evidence review](https://github.com/tkupilik/ecmpilot-gw/blob/master/docs/research/hvac-passive-review-2026-11-15.md).

## Display controls

The phone preview has its own fixed header tabs. Android Auto uses a single
host-rendered row of three tab actions; the Surface does
not draw duplicate tabs underneath it. The name and connection status appear at
the left of the same header row, with content immediately below. On Car App API 5
and later the tab actions remain visible; older hosts retain their standard
auto-hide behavior. Controls never move or resize the content. There is no
additional blank row above the header. The selected tab requests the dashboard's
blue background color; the host controls button shape, typography and final
appearance and may override that color. All three Consumption views share the
right-hand estimated-range, last-50-km average and remaining-energy panel.
Two larger **100 km / 200 km** buttons sit at the bottom of that panel; they
select the Distance/History window, independently of the fixed 50 km range
baseline. Existing 50 km display selections become 100 km.

Consumption has no internal tab bar; its content uses the area below the main header.
Three dots below the main content indicate the active view.
Press the selected **Consumption** header button again to cycle **Trip -> Distance -> History -> Trip**.
Entering Consumption from another main tab preserves the last view. The phone preview behaves the same way.
Swipe left/right across Consumption to move between Trip, Distance and History.
The main content follows the drag and settles with a short slide animation; the
range panel and position dots stay fixed. Short drags return to the current view.
At the first/last view the content resists an outward drag without wrapping.
AA has no finger-up callback, so slow drags settle after a 160 ms pause in scroll
events; a fling settles immediately.
The phone preview supports the same gesture and retains vertical sheet scrolling.
AA uses the host's Surface scroll/fling callbacks, with one switch per gesture;
the existing PAN action enables these inputs on supported hosts. Head units may
not deliver touch gestures, so the larger tab buttons remain available.
See [Android's Surface input requirements](https://developer.android.com/reference/androidx/car/app/navigation/model/NavigationTemplate).

Malformed or out-of-range telemetry invalidates only the affected reading; other
INFO CAN, OBD, history and energy values in the response remain available. Missing
OBD fields become unknown, replacing cached values rather than making them fresh.
Energy totals and raw research fields preserve individual unknown values in the
CSV log. Calculations requiring an unavailable counter wait for the next usable
sample and retain their preceding baseline. A malformed optional configuration
section is unavailable without interrupting polling of the remaining sections.

## Connection and live data

```mermaid
flowchart LR
    AA["Android Auto display"] <-->|"Projection"| App["eCMPilot phone"]
    App <-->|"Wi-Fi UDP preferred / Bluetooth fallback"| GW["Gateway"]
    GW <-->|"Wired INFO CAN"| Car["Vehicle status / controls"]
    GW <-->|"Bluetooth"| ELM["ELM327 in OBD socket"]
    ELM <-->|"HSCAN"| ECU["Battery / thermal ECUs"]
```

The phone uses its existing GW connection and never connects to ELM directly.
While eCMPilot is open **or Android Auto is connected**, it renews an OBD session
every five seconds. With a saved adapter, GW connects and initializes ELM once,
then repeats a twelve-slot round containing the ten other passive IDs and two
evenly spaced energy-counter slots. Every slot accepts its first usable frame
or waits up to two seconds, plus ELM stop/filter command time. Live and one-shot
acquisition use the same receive behavior. Every new energy sample is counted
against the previous usable one regardless of age. Acquisition is sequential,
not simultaneous.

The AA session keeps the connection active when the phone is locked or another
AA app is displayed. Closing the phone screen alone does not end an active AA
session. Sustained projection and combined phone/ELM radio operation still need
validation on a head unit and gateway.

When neither consumer is active, the app releases the session after its normal
short background grace period. If it disappears or communication fails, GW
expires the session after 30 seconds, stops monitoring and releases ELM. Adapter
discovery/saving temporarily releases the live session first. ELM disconnecting
preserves the phone BLE host/link.

Opening the app starts **passive sampling only**. It sends no vehicle wake or UDS
request. Sleeping ECUs may supply no new observations. Explicit and automatic
refresh retain the separate wake/read sequence; without an app session they
request the original one-shot OBD sample.

## Android Auto test builds

The AA service is included in **debug** and **carTest**, not the public **release**
variant. This reuses the Android Dash NavigationTemplate surface implementation
for private testing. Google restricts that template to navigation applications;
this dashboard has no turn-by-turn navigation and is **not a Play-ready AA
category declaration**. See the [official template restrictions](https://developer.android.com/training/cars/apps/navigation).
Existing release tags and published Play artifacts are unchanged.

| Variant | App label | Package | Version code | Installation |
| --- | --- | --- | --- | --- |
| `debug` | eCMPilot Dev | `cz.ecmpilot.debug` | 3 | Local APK / USB; phone preview and DHU |
| `carTest` | eCMPilot | `cz.ecmpilot` | 9 | Signed private AA AAB through Play internal testing/sharing |
| `release` | eCMPilot | `cz.ecmpilot` | 3 | Existing phone-only release channel |

Dev and Play can coexist because their package IDs differ. They have independent
settings, permissions and gateway client identities. `carTest` and `release`
share the existing Play package and upload key; they are alternative builds of
one Play app, not two side-by-side applications. Increase the carTest version
code in `app/build.gradle.kts` before a later internal-track upload if code 9 has
already been used.

For a real vehicle, install the AA test build through Play. The AA **unknown
sources** switch does not apply to Car App Library apps, including this one.
Use [Internal App Sharing or an internal test track](https://developer.android.com/training/cars/testing#test-in-real-vehicles).
A local Dev APK alone does not establish real-car AA availability.

```powershell
.\dev.ps1 build -Offline
.\dev.ps1 carTest -Offline
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
Private signed APK: `app/build/outputs/apk/carTest/app-carTest.apk` when the local
upload signing configuration is present. Test with Android Auto developer
settings with a Play-installed build, or the Desktop Head Unit for local development. Configure values and grant the existing
Bluetooth/local-network permissions on the phone first.

## Diagnostic extension boundary

No automatic UDS reads or general diagnostic wire service are enabled here.
GW has a tested fixed-capacity queue backend with **four slots**, retained
responses, duplicate IDs and acknowledgment. It is not yet connected to an ELM
executor or UDP/BLE operation. Existing observation polling continues;
100–200 ms result polling belongs to the later diagnostic phase.

Future DID scheduling and decoding belong in the app. GW will serialize one
request/response exchange with passive samples through its single ELM owner,
without changing filters during an exchange. See [GW/OBD protocol](gateway-obd.md).

Renderer/layout code adapted from Android Dash retains its BSD-3-Clause license
in [third-party notices](../third_party/NOTICE.md) and the APK license assets.

## Energy-monitor validation (2026-11-20)

The 158.8 km road log established descending regeneration and bidirectional net
energy in the first counter. A trimmed morning section gives approximately
21.96 kWh/100 km versus 21.9 on the vehicle trip display. The corrected firmware
compiled and 37 focused GW tests passed, including large monotonic increments,
bidirectional wrap, acquisition, sessions and BLE framing. The app passed 122 JVM
tests and debug lint with no errors. Two on-device checks verified rendering of
all Consumption views, scroll/fling deduplication and migration with preservation
of original history/raw data. The updated Dev APK was installed in place.
Gesture delivery on the actual head unit and the corrected meter on a new drive
remain hardware checks. The firmware is prepared for manual OTA installation.

## Display-control validation (2026-11-16)

The updated Dev APK compiled, passed debug lint and was installed on the test
phone. DHU showed one system tab row sharing the header with the app name and
connection status, with the selected tab in the requested blue. Overview and
Consumption were displayed without duplicate tabs or a kilometre header action;
the distance buttons remained beside the Consumption graph. API 5+ tab actions
request persistent visibility. The host still controls their shape and typeface.

## Layout validation (2026-11-15)

The new layout passed 114 JVM tests and debug/carTest lint with no errors.
Dev APK, signed carTest APK/AAB (version code 6), and instrumentation APK
assembly completed. APK signatures and the AAB signature were verified.
The accompanying GW firmware compiled for ESP32-S3; 59 related host tests
passed, including precise-odometer decoding and the 1,024-byte reply limit.
The complete GW research/DBC suite was not verified: its local Python
environment lacks optional research dependencies.

No firmware or app installation was performed for this layout validation.
Instrumentation tests, actual AA projection/touch interaction, readability on
the head unit and driving-data calibration remain hardware checks. This build
does not introduce UDS requests.

## Earlier channel validation (2026-11-14)

The previous channel build passed 99 JVM tests, debug/carTest lint, both APK
builds, instrumentation APK assembly and signed carTest AAB assembly. APK package
IDs, labels and versions and the AAB signature were checked. The final Dev APK was
installed on a Samsung A55 with migrated connection settings. Three demo UI
checks passed: both dashboard pages, charging-time changes and gateway automatic
refresh configuration. The real connection remained in the same process for
115 seconds without a new crash; the original settings were verified after
tests. Actual Android Auto projection and sustained ELM/phone/MQTT coexistence
remain hardware checks.
GW at that point passed 408 host tests and ESP32-S3 compilation. Those results
predate the dashboard layout and precise-odometer changes described above.

## One-time move from the old USB build

Older USB builds also used `cz.ecmpilot` with the debug signing key. They cannot
be replaced in place by a differently signed Play build. Remove that old USB
installation once, then install eCMPilot from its Play test link. Uninstalling
removes that installation's local settings; note the connection settings first.
Install the new **eCMPilot Dev** APK separately for local work. Future Dev updates
use `adb install -r` on `cz.ecmpilot.debug` and leave the Play installation alone.
The build/install helper never uninstalls either app automatically.
