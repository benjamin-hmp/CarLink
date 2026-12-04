# Duke 390 and personal wireless CarPlay
Status: implementing. Base 7a696efb.
1. Duke garage: persist front/rear cold pressure readings, reminders after rain/wash, parts with records, warning notes and manual links. Gate from KTM settings.
2. Vehicle telemetry: user-initiated, read-only connection to a paired compatible ELM327 adapter, supported coolant and diagnostic codes. Manual tyre readings available independently of optional sensor hardware.
3. CarPlay: touch response profile, latency measurement with explicit measurement boundaries, frame rate and resolution comparison, persisted Wi-Fi band choice, bounded recovery after a wireless drop respecting manual disconnect.
4. Integrate, run scoped tests, review, build debug APK and verify package, install/open via authorized ADB. Record iPhone projection/touch response and vehicle telemetry as pending until exercised on hardware.
Dependencies: Android SDK/NDK, JDK 25, local authorized CarPlay identity, authorized Android device, paired iPhone and compatible vehicle adapter. Keep sensitive material out of Git.
