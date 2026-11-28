# Android Auto

eCMPilot can display vehicle data on an Android Auto screen while the phone
continues talking to the gateway. The dashboard is included in the private AA
test build, currently **0.3.0-aa-test, build 13**. The phone-only public release
and the local **eCMPilot Dev** build remain separate installation channels.

## A look at Consumption

![Consumption dashboard demo with consumption, average speed, pause marker and range panel](screenshots/demo-aa-consumption-2026-11-28.png)

**Demo preview, captured on Android on 2026-11-28.** These are illustrative data
from the same dashboard renderer used by Android Auto, not a road recording or
a screenshot of a physical head unit. Android Auto supplies its own tab buttons,
so their final appearance can differ. The separate [live-vehicle gallery](screenshots/README.md)
contains real phone/GW observations.

The green curve shows consumption over distance, smoothed over the preceding
10 km. Amber shows average speed for recordings with timing information. A
**Pause** line marks an interruption in recording. The curve remains continuous
when the car did not travel unrecorded distance; a true coverage gap stays empty.
The side panel keeps estimated range, the last-50-km driving average, remaining
energy, battery SOC and the vehicle's latest five-minute consumption value visible.

## Three dashboard tabs

- **Overview:** ten selectable values in a five-by-two layout on a wide screen.
  Temperatures use mint accents, energy and consumption use lavender, and other
  readings use light blue. Choose values, their order and text sizes on the phone.
- **Consumption:** Trip, Distance and History views. Trip follows the current
  Android Auto session. Distance summarizes the selected **200 / 500 km** window;
  History plots consumption and, for new timed recordings, average speed. The
  default window is 200 km. Used, Recovered and Net describe battery energy;
  consumption and estimated range use Net.
- **HVAC:** an air-path view from Intake through Evaporator and Heater to the
  cabin. It shows available temperatures, setpoints and intake airflow. Unknown
  equipment states stay unavailable; temperatures do not establish heater power.

Press the main **Consumption** button again to cycle through
**Trip -> Distance -> History -> Trip**. Swipe horizontally where supported;
three dots show the selected view. Content follows a swipe while the range panel
stays fixed. The large **200 km / 500 km** controls remain at the bottom right.
Changing zoom does not change the fixed last-50-km baseline for estimated range.

Android Auto draws the three main tab buttons. On Car App API 5+ hosts they are
requested to stay visible; older hosts can hide them automatically. Showing or
hiding host controls does not move the dashboard content. The selected tab
requests a blue background, but the host controls shape, font and final styling.
Some head units do not forward gestures; the Consumption button remains usable.

## How the car data reaches the screen

```mermaid
flowchart LR
    AA["Android Auto screen"] <-->|"USB / wireless projection"| App["eCMPilot phone"]
    App <-->|"Wi-Fi preferred / Bluetooth fallback"| GW["Gateway in the car"]
    GW <-->|"Wired INFO CAN"| Car["Vehicle status"]
    GW <-->|"Bluetooth"| ELM["Optional ELM327 in OBD socket"]
    ELM <-->|"HSCAN"| Battery["Battery / thermal data"]
```

The phone uses its existing gateway connection and never connects to ELM
directly. A saved compatible OBD adapter supplies additional battery and thermal
readings. Without it, the dashboard still shows the available INFO CAN values.
Missing measurements show `-`; stale readings turn grey after five minutes.

Android Auto keeps the connection and passive OBD sampling active even when the
phone is locked or another AA app is displayed. Closing the phone screen alone
does not end an active AA session. When both the app and AA are inactive, the
lease is released; GW expires a lost lease after 30 seconds. Opening the app or
AA does not wake the vehicle. Sleeping ECUs may supply no new HSCAN readings.

GW extends energy counters; the phone stores distance history and synchronizes
it into the dashboard. Existing history is retained during upgrades. There is
no separate gateway history buffer. See [how the dashboard calculates consumption](dashboard.md)
for smoothing, range calculations, recording gaps and CSV export.

## Install and configure

1. Install the **AA-enabled Play test build** from its existing test link.
   For a real head unit, use Play Internal App Sharing or an internal testing
   track. A locally installed Dev APK is intended for the phone preview and DHU.
2. Open eCMPilot on the phone, select the real gateway and grant its existing
   Bluetooth/local-network permissions. Confirm that vehicle readings load.
3. Open **Dashboard** at the bottom of Home. Select the ten Overview values,
   arrange them and adjust the two text-size controls.
4. Connect the phone to the car's Android Auto by USB or wireless projection and
   open eCMPilot from the AA launcher.

**eCMPilot Dev** uses package `cz.ecmpilot.debug` and can coexist with the Play
app `cz.ecmpilot`; their settings and permissions are independent. If an old
USB debug installation still occupies the Play package, record its settings
before removing it. Do not uninstall an existing Play app to update it normally.
See [release channels and signed builds](releasing.md).

## Test-build limits

AA support is currently a private experiment using the NavigationTemplate
surface adapted from Android Dash. This dashboard does not implement navigation;
this implementation does not establish eligibility for public AA distribution.
See [Google's navigation-template requirements](https://developer.android.com/training/cars/apps/navigation)
and [testing on a real head unit](https://developer.android.com/training/cars/testing#test-in-real-vehicles).
The AA unknown-sources switch does not replace the trusted-source installation
requirement for Car App Library apps.

The phone preview and AA share the same content renderer. Desktop Head Unit
(DHU) is useful for local checks; use the Dev APK and Android Auto's head-unit
server as described in [Google's DHU guide](https://developer.android.com/training/cars/testing/dhu).
The demo image above is a renderer capture, not a DHU host screenshot. Layout and
input behavior can vary on the actual vehicle display.

No automatic UDS queries or general diagnostic service are enabled by the
dashboard. Gateway-owned UDS execution and phone-side DID scheduling remain
planned. See [GW/OBD boundaries](gateway-obd.md).

The latest Play bundle passed **143 JVM tests**, carTest lint with no errors,
App Bundle validation and upload-certificate checks. The live phone gallery was
captured against the real vehicle over BLE on **2026-11-28**; real head-unit
compatibility and sustained radio coexistence remain separate hardware checks.

[Back to project](../README.md) · [Phone dashboard and energy history](dashboard.md)
