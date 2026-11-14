# Dashboard and Android Auto

Open **Dashboard** in the Home menu to configure two pages, each with one to
eight values. Select values, change their order with **Up / Down**, and adjust
number and small-text sizes. The phone preview uses the same renderer as the
Android Auto display. Settings are saved on the phone; they do not change GW.

Available values include the main INFO CAN vehicle status and all 27 existing
HSCAN/OBD observations. Missing values show `-`. Values retain their own ages and
dim after five minutes or when GW disconnects. Power and current direction are
not inferred from unsigned measurements.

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
then repeats the ten exact-ID passive samples. Missing IDs can each take two
seconds; acquisition is sequential, not a simultaneous snapshot.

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
| `carTest` | eCMPilot | `cz.ecmpilot` | 5 | Signed private AA AAB through Play internal testing/sharing |
| `release` | eCMPilot | `cz.ecmpilot` | 3 | Existing phone-only release channel |

Dev and Play can coexist because their package IDs differ. They have independent
settings, permissions and gateway client identities. `carTest` and `release`
share the existing Play package and upload key; they are alternative builds of
one Play app, not two side-by-side applications. Increase the carTest version
code in `app/build.gradle.kts` before a later internal-track upload if code 5 has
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

## Validation (2026-11-14)

The current channel build passed 99 JVM tests, debug/carTest lint, both APK
builds, instrumentation APK assembly and signed carTest AAB assembly. APK package
IDs, labels and versions and the AAB signature were checked. The final Dev APK was
installed on a Samsung A55 with migrated connection settings. Three demo UI
checks passed: both dashboard pages, charging-time changes and gateway automatic
refresh configuration. The real connection remained in the same process for
115 seconds without a new crash; the original settings were verified after
tests. Actual Android Auto projection and sustained ELM/phone/MQTT coexistence
remain hardware checks.
GW previously passed 408 host tests and ESP32-S3 compilation; this channel change
does not modify gateway firmware.

## One-time move from the old USB build

Older USB builds also used `cz.ecmpilot` with the debug signing key. They cannot
be replaced in place by a differently signed Play build. Remove that old USB
installation once, then install eCMPilot from its Play test link. Uninstalling
removes that installation's local settings; note the connection settings first.
Install the new **eCMPilot Dev** APK separately for local work. Future Dev updates
use `adb install -r` on `cz.ecmpilot.debug` and leave the Play installation alone.
The build/install helper never uninstalls either app automatically.
