# Android release builds

The first signed distribution build is **0.3.0**, version code **3**, package
**`cz.ecmpilot`**. The root [changelog](../CHANGELOG.md) records each release;
keep subsequent work under Unreleased until another version is prepared.

## Upload key

Google Play takes an **Android App Bundle (`.aab`)** for a new app. The upload key
signs this bundle; Play App Signing signs the APKs delivered by Google. See the
[official signing guide](https://developer.android.com/studio/publish/app-signing)
and [App Bundle overview](https://developer.android.com/guide/app-bundle).

For a first release only, generate a local PKCS12 upload key:

```powershell
python tools/create_upload_key.py --keytool "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"
```

The helper generates an RSA-3072 key valid for 10,000 days, using a random
password passed to keytool through its environment, and creates:

- `signing/ecmpilot-upload.p12`: private upload key.
- `signing/release.properties`: local Gradle settings, including its password.
- `signing/ecmpilot-upload-cert.pem`: public upload certificate.

The helper never overwrites existing files or prints the password. Back up the
**keystore and release.properties together** to secure storage outside the working
copy. These files are ignored by Git; a clone alone cannot reproduce signing.
The PEM certificate is public and can be supplied to Play Console when requested.
Do not create another key for an update to the same Play app.

To use an existing key on another machine, restore it and the local configuration.
[release-signing.properties.example](../release-signing.properties.example)
documents the four required properties. `storeFile` is relative to the repository
root. Never put real passwords into the example file.

## Build and verify

```powershell
.\dev.ps1 release -Offline
```

Or, with Java/Android SDK configured:

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:bundleRelease :app:assembleRelease
```

The release build is not debuggable, does not include the debug-only Compose
tooling dependency, and requires the local release-signing configuration. Missing
keys fail packaging rather than silently producing a successful unsigned release.

| Artifact | Build output |
| --- | --- |
| Play upload | `app/build/outputs/bundle/release/app-release.aab` |
| Direct-install release APK | `app/build/outputs/apk/release/app-release.apk` |

Verify the APK with Android SDK `apksigner verify --verbose --print-certs` and
`zipalign -c -P 16 -v 4`. Verify the bundle with JDK `jarsigner -verify`; an upload
certificate is self-signed, so a missing public CA trust chain is expected.
Check package/version, non-debuggable manifest, signer identity and archive
contents; keep SHA-256 hashes alongside the copied artifacts.

The direct APK uses the upload certificate. It need not match Google's eventual
Play distribution certificate, and it differs from the development debug key.
Those channels cannot necessarily update each other in place. Installing over
the existing phone development app is not part of release preparation.

## Source commit and tag

1. Increase versionName and the monotonically increasing versionCode.
2. Finalize the dated changelog and release notes, then run the release checks.
3. Commit the reviewed source/documentation with no signing files or binaries.
4. Package again from the clean commit so embedded version-control metadata
   matches it. If the previous build preceded the commit, explicitly refresh
   that metadata before packaging:

```sh
./gradlew :app:extractReleaseVersionControlInfo --rerun-tasks
./gradlew :app:bundleRelease :app:assembleRelease
```

5. Verify the final artifacts and create an annotated version tag on that exact commit:

```sh
git tag -a v0.3.0 -m "eCMPilot 0.3.0"
```

Check that the working tree is clean and record the commit with the artifact
hashes. Pushing the commit/tag and uploading to Play Console are separate steps;
a local tag does not publish a release or change an existing tag.

The English Play release-note text is in
[releases/0.3.0/en-US.txt](releases/0.3.0/en-US.txt). The Play Console app entry,
Play App Signing, store listing, privacy/data declarations and chosen test or
production track still need to be completed before distribution.


## Private Android Auto test channel and local development

The local **debug** build now uses package `cz.ecmpilot.debug`, label
**eCMPilot Dev** and the existing debug key. It installs alongside the Play app;
its settings and runtime permissions are separate.

The **carTest** variant includes the private AA dashboard, retains Play package
`cz.ecmpilot` and uses the existing upload key. Its first test bundle uses version
code **4**, following public release code 3. The current bundle is code **12**,
version name **0.3.0-aa-test**. It includes the ten-value Overview, HVAC view,
persistent system tabs and the new energy-based Trip / Distance / History views.
It replaces the instantaneous-consumption chart and six-slot range estimate.
New energy recording requires the accompanying energy-meter GW firmware;
older GW firmware keeps its existing observations but supplies no energy meter.
Code 12 isolates invalid telemetry per reading, retains valid neighbouring
values and prevents malformed optional sections from interrupting gateway polling.
It supersedes code 11. Code 11 fixes signed Net parsing: a negative balance no longer rejects a gateway
response, interrupts polling or hides HSCAN readings. Code 10 is superseded.
Code 10 introduced the following changes: it corrects Net to use the signed bidirectional first battery counter and
uses the full modulo range of the monotonic Used/Recovered counters. It needs
the matching corrected GW energy-meter firmware. It also adds the 10 km smoothed
history, shared range panel, 100/200 km controls, animated swipes, view dots,
Consumption-button cycling and colored Overview values. Original raw observations
and historical summaries are retained. Code 9 is the earlier energy-meter build;
code 7 is the earlier dashboard-layout build.
Build it with:

```powershell
.\dev.ps1 carTest -Offline
```

Upload `app/build/outputs/bundle/carTest/app-carTest.aab` through Play Console
Internal App Sharing or an internal test track, then install using the generated
Play link. Increment the carTest version code before later internal-track uploads. All
tracks share the package version-code history; the next public release must
also use a fresh code above any already uploaded test version.
Do not create a new Play package or upload key.
[English test release notes](releases/0.3.0-aa-test/en-US.txt) are ready to paste
into Play Console. The existing release variant
remains phone-only; this private NavigationTemplate experiment does not establish
eligibility for public AA distribution.

For Car App Library applications the AA unknown-source option does not replace
trusted-source installation; see [official AA test instructions](https://developer.android.com/training/cars/testing#test-in-real-vehicles).
The separately signed `app-carTest.apk` is useful for artifact verification, but
it cannot necessarily replace a Play-signed installation via USB.

If an old USB debug install still occupies `cz.ecmpilot`, remove it once before
installing the Play version. Note its settings first: uninstalling removes local
app data. The helpers do not uninstall or erase anything. New local installs use
`cz.ecmpilot.debug/cz.ecmpilot.MainActivity` and do not conflict with Play.
