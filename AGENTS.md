# Agent guide: eCMPilot Android

## Scope and starting work

This file applies to this repository. Read `README.md`, inspect `git status --short`,
and read the feature guide before editing. Preserve existing uncommitted work;
never assume a dirty file is disposable. Follow the user's current scope: an
analysis-only request does not authorize code/settings changes or vehicle actions.
Communicate with the user in Czech when they do; app text, code comments and
repository documentation are in English. Write user-facing copy for ordinary
users, without developer notes or unsupported claims.

Companion firmware: `../ecmpilot-gw` (local checkout commonly
`C:/work/bev/ecmpilot-gw`). Check both sides for protocol changes. Update existing
feature docs and `CHANGELOG.md`; keep this file a navigation guide, not a test diary.
Current code and captures establish behavior; distinguish intended behavior,
implemented behavior, host verification and physical vehicle validation.

## Architecture and code map

- Kotlin / Jetpack Compose / Material 3. Toolchain and versions are defined in
  `app/build.gradle.kts` and the Gradle wrapper.
- `data/PilotRepository.kt` owns polling, state, settings workflows and command
  receipts. `model/` contains typed observations/settings. `protocol/Protocol.kt`
  implements the shared gateway wire contract and demo replies.
- `protocol/PreferredConnection.kt`, `data/LocalConnection.kt`, `data/BleConnection.kt`
  and discovery helpers select transports. Wi-Fi/UDP is preferred; BLE is the
  fallback. While on BLE, probe UDP in the background (currently every 5 s).
  Preserve request identity/duplicate suppression across transport changes.
- Phone -> GW and GW -> ELM are separate BLE links. The app never connects to ELM
  directly. All current HSCAN sampling is gateway-owned; normal reads/opening the
  app do not wake the vehicle. Explicit Refresh is a vehicle action.
- `ui/` contains Compose screens. `dashboard/` contains shared drawing, settings,
  history and consumption logic. Android Auto integration is under
  `app/src/debug/java/cz/ecmpilot/car/`, also used by the `carTest` variant.
- GW owns persistent automation/settings (refresh, sleep, SOC limit and schedules).
  The phone edits them through the protocol; do not create a second scheduler.
- General UDS forwarding/execution is planned, not a completed dashboard feature.
  Future DID scheduling/decoding belongs in the app; GW serializes adapter access.

## Data and behavior that must be preserved

- Invalid/missing telemetry invalidates only that reading or optional section,
  never an otherwise usable response or connection. Keep structural/identity
  validation. Do not retain a previous value as a newly valid observation.
- Preserve original per-signal timestamps, units and validity across polling,
  reconnects and transport changes. Re-reading a cache does not refresh its age.
- ELM is optional. Its timeout/disconnect must not disable INFO vehicle controls,
  MQTT or phone-GW connectivity. The OBD fault popup is separate from vehicle
  command feedback and appears once per app session; details remain in Gateway.
  Old persisted command results must not replay as new popups after app restart.
- Charging schedules are high-tariff pause intervals, executed by GW using the
  car's floating date/time, with no phone timezone/DST conversion. Manual delayed
  charging is not a scheduler-owned pause. See the corrected firmware behavior
  in `../ecmpilot-gw/docs/off-peak-charging.md`; older app schedule prose may lag it.
- Charge limit is 30-100%, with the disabled slider still visible. Temperatures
  use one decimal place and cell voltages three; labels do not use Candidate.

## Energy and dashboard invariants

Read `docs/dashboard.md` and `../ecmpilot-gw/docs/energy-meter.md` before changes.
Consumption comes from differences of extended energy totals and odometer,
not instantaneous consumption sampled once per kilometre or the vehicle's six
history slots. Net battery energy is signed/bidirectional; Used and Recovered
are monotonic totals. Net feeds consumption, Trip energy and estimated range.
Do not infer a motor/HVAC split or resurrect Untracked without new evidence.

History lives on the phone in SQLite (currently up to 6,000 bins per gateway).
Preserve recorded data and schema migrations; demo history stays isolated.
Do not discard usable energy baselines merely because time passed or transport
was interrupted. Boot/meter epochs and recorded coverage determine continuity.
Join distance-contiguous recordings across AA pauses; mark pauses, retain real
coverage gaps. Plot a trailing distance-weighted 10 km average, with average
speed from measured bin duration. Windows are 200/500 km, default 200; range uses
a separate fixed 50 km baseline. Vehicle history slots remain separate readings.

Overview / Consumption / HVAC are fixed main tabs. AA uses host controls with
stable content geometry; do not restore duplicate drawn tab bars or Page buttons.
Consumption cycles Trip / Distance / History via its main button and supports
swipe with three dots. Shared sidebar and zoom buttons stay fixed. See
`docs/android-auto.md`; do not assume every AA host supports every gesture.

## Build, test and release

Run from the repository root (Windows):

```powershell
.\dev.ps1 build -Offline
.\dev.ps1 check -Offline
.\dev.ps1 carTest -Offline
```

`check` runs JVM tests/lint without a device; `carTest` also builds signed AAB/APK
and checks that variant. Use focused regression tests for behavior changes and
the appropriate lint/build. Do not run device instrumentation blindly: some
runners uninstall/reset apps. See `docs/testing.md` and `docs/releasing.md`.

- `debug`: `cz.ecmpilot.debug`, eCMPilot Dev; local development/USB.
- `carTest`: `cz.ecmpilot`, existing upload key, private Play AA test channel.
- `release`: existing `cz.ecmpilot` phone-only distribution; not interchangeable
  with `carTest` when AA is requested. Play uploads use AAB, direct installs APK.
- Read current variant version codes and existing release artifacts before
  choosing a new code; all Play tracks share a monotonically increasing sequence.
- Never regenerate the existing upload key or expose `signing/release.properties`.
  Verify AAB/APK signatures against the existing certificate, package/version,
  non-debuggable status, AA service where applicable, bundle integrity and 16 KB
  alignment. Keep notes, checksums and a source-state manifest with artifacts.
- Building, tagging, uploading to Play and installing on a device are separate
  actions. Report exactly which happened; do not imply a built artifact is live.

Local build cache: `artifacts/gradle-home-dashboard`; `dev.ps1` discovers Android
Studio JBR/SDK. Optional local ADB helper: `artifacts/adb-client.py` uses an already
running server. Check actual connected devices rather than assuming a serial.
Preserve phone settings/history and restore temporary demo/test settings. A locked
or disconnected phone is not grounds to erase/reinstall the Play app.

## References and local handoff checkpoint

Start with `docs/protocol/udp-v0.md`, `docs/gateway-obd.md`, `docs/dashboard.md`,
`docs/android-auto.md`, `docs/testing.md`, `docs/releasing.md`, and
`third_party/NOTICE.md`. Preserve imported attribution/licenses.

Checkpoint 2026-11-29 (recheck before acting): private Play build 14 was prepared
under `artifacts/releases/0.3.0-aa-test-14/`, signed/validated with 149 JVM tests
and no lint errors. It includes optional OBD fault reporting. No Play upload or
Git tag was performed in that preparation. Charging-schedule repair is in GW
firmware, not the APK. Both checkouts had uncommitted changes; inspect current
status and release manifests instead of relying on this dated checkpoint.
