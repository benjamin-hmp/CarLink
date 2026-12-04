# Duke 390 and personal wireless CarPlay
Implementation reviewed and submitted in [PR #2](https://github.com/benjamin-hmp/CarLink/pull/2). Hardware acceptance remains open. Base 7a696efb.
1. Duke garage: persist front/rear cold pressure readings, reminders after rain/wash, parts with records, warning notes and manual links. Gate from KTM settings.
2. Vehicle telemetry: user-initiated, read-only connection to a paired compatible ELM327 adapter, supported coolant and diagnostic codes. Manual tyre readings available independently of optional sensor hardware.
3. CarPlay: touch response profile, latency measurement with explicit measurement boundaries, frame rate and resolution comparison, persisted Wi-Fi band choice, bounded recovery after a wireless drop respecting manual disconnect.
4. Integrate, run scoped tests, review, build debug APK and verify package, install/open via authorized ADB. Record iPhone projection/touch response and vehicle telemetry as pending until exercised on hardware.
Dependencies: Android SDK/NDK, JDK 25, local authorized CarPlay identity, authorized Android device, paired iPhone and compatible vehicle adapter. Keep sensitive material out of Git.

## Verification on December 4, 2026

- The debug APK was built, signature-verified and launched on an Android 15 emulator. UI checks exercised KTM selection, logging a wash, the resulting chain-care reminder, the ECU reader entry and the direct-output touch comparison.
- App and focused Duke, touch-response and connection tests passed. The resource collision check found zero unreviewed collisions. Three upstream symbolic-link tests in `carplay-shared` failed on this Windows account, which lacks permission to create symbolic links.
- In the five-suite run, four `carplay-common` tests could not start `sh`. All 16 tests in their class passed on retry with Git for Windows on PATH. The overlapping retry also prevented the broad common suite from finalizing its binary report. The full five-suite invocation did not pass.
- Local deliverable: `CarLink-Duke-A07-debug.apk`, SHA-256 `0e6aafc70270ff28723124a2f50576960082b9084b2502d4ba11e349669b53ac`.
- ADB rejected installation on the physical handset as unauthorized. Both required CarPlay accessory identity files are absent from this APK. Follow [Building and testing](../../docs/BUILDING.md#carplay-authentication-files-not-in-git) for a locally provisioned build. iPhone projection, touch latency, wireless recovery, ECU and TPMS await physical testing.
