# Dashboard and consumption history

Open **Dashboard** in the Home menu. The display has three fixed tabs:
**Overview**, **Consumption**, and **HVAC**. Overview has one configurable page
with up to ten values (five columns by two rows on a wide display). Select values,
change their order with **Up / Down**, and adjust number and small-text sizes.
Existing first-page selections migrate to the new layout; the second page is
retired. These display settings are saved on the phone. For Android Auto features,
installation, controls and a demo screenshot, see the separate
[Android Auto chapter](android-auto.md).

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
disconnects. Distance summarizes the last **200 / 500 km**; History uses
the same distance selection for net consumption and average speed. With no earlier
history, the distance axis starts at zero and fills to the right. Once full,
it becomes a moving window. The plotted curve uses a trailing, distance-weighted
**10 km** average, recomputed at every stored energy/distance point. Earlier
points outside the selected zoom still contribute to the smoothing window.
The green/cyan line and gradient fill are display-only; raw bins, total energy,
summary averages and the range calculation are not smoothed.

AA session boundaries appear as dashed **Pause** markers. The consumption curve
and its 10 km smoothing continue across a pause when the recorded distance
intervals meet. A new session alone does not create a gap or reset smoothing.
Distance travelled without coverage remains a real gap, even within one session.
Each plotted bin covers its complete recorded interval, including the first
kilometre after reconnecting. No energy is fabricated for the disconnected time.

New recordings also store the elapsed observation time for each distance bin.
The thin amber curve shows **Average speed**, with a separate right-hand km/h
axis, calculated as distance divided by accumulated measured time. Traffic-light
stops within a driving interval contribute to its duration; pauses between AA
sessions do not. Original source ages remove polling delay from observation
timing. Missing timing leaves speed unavailable without discarding energy.
Existing bins retain their energy/distance values and have no invented speed;
the speed curve and axis appear when timed bins are available.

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
Schema 4 adds a nullable elapsed-time column to distance bins; upgrading preserves
the existing archive and raw snapshot log. All history remains on the phone;
no gateway task, RAM history buffer or firmware change is introduced.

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

The phone preview has fixed Overview / Consumption / HVAC tabs. The three
Consumption views share a right-hand panel with estimated range, the fixed
last-50-km driving average, remaining energy, **Battery SOC** from INFO CAN and
**Last 5 min** from the first vehicle consumption-history slot. The last two
use the same value size as the 50 km average and retain their own source ages.
Vehicle-history consumption does not feed the distance graph or range calculation.

Two larger **200 km / 500 km** buttons select the Distance/History window. The
default is 200 km; previous 50/100 km selections migrate to 200 km. Three dots
below the content identify Trip, Distance or History. Re-select **Consumption**
to cycle through them, or swipe horizontally across its content. The content
follows the drag and settles with a short animation while the side panel stays
fixed. Short drags return to the current view; the first/last view does not wrap.
The surrounding settings sheet still scrolls vertically.

Android Auto's system controls, gesture support and host-specific behavior are
described in [Android Auto](android-auto.md).

Malformed or out-of-range telemetry invalidates only the affected reading; other
INFO CAN, OBD, history and energy values in the response remain available. Missing
OBD fields become unknown, replacing cached values rather than making them fresh.
Energy totals and raw research fields preserve individual unknown values in the
CSV log. Calculations requiring an unavailable counter wait for the next usable
sample and retain their preceding baseline. A malformed optional configuration
section is unavailable without interrupting polling of the remaining sections.

## Connection and live data

The phone uses the existing gateway connection: reachable Wi-Fi/UDP is preferred,
with Bluetooth as fallback. It never connects directly to ELM. An open app or
active AA projection renews a gateway-owned passive OBD session every five
seconds. The current GW uses six receive windows, including a selective group
for seven slow battery/thermal IDs and two separate energy-counter samples.
It retains initialized ELM across rounds and releases it when the app/AA lease
ends. Opening a session sends no vehicle wake or UDS request.

See [gateway and OBD setup](gateway-obd.md), the gateway's
[acquisition layout](https://github.com/tkupilik/ecmpilot-gw/blob/master/docs/obd-sampling-plan.md),
and [AA connection lifetime](android-auto.md#how-the-car-data-reaches-the-screen).

## Validation and diagnostic boundary

The current build passes 143 JVM tests and carTest lint without errors. Physical
phone checks covered history migration, all Consumption views and live
vehicle-data screenshots. The [gallery](screenshots/README.md) separates live
captures from demo images. Recorded vehicle data supported the corrected net
energy interpretation; an approximately 73 km section gave 21.96 kWh/100 km
against 21.9 shown by the vehicle trip display.

The existing gateway diagnostic queue has four slots with retained responses,
duplicate IDs and acknowledgment. It is not connected to a general UDS wire
service or ELM executor. Future DID scheduling/decoding belongs in the app, with
GW serializing exchanges through its ELM owner. See [GW/OBD protocol](gateway-obd.md).
Renderer code adapted from Android Dash retains its BSD-3-Clause attribution
in [third-party notices](../third_party/NOTICE.md).
