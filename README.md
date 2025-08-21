# PelOverlay (Direct Binder Only)

This build focuses solely on binding to Peloton's AffernetService to read bike metrics without root.

What it does:
- Binds to `com.onepeloton.affernetservice` using action `com.onepeloton.affernetservice.IBikeInterface`
- Periodically logs binder alive and selected metrics (RPM, Power, Resistance) using direct binder transact
- Runs as a foreground service (`MetricsLoggerService`)

What it does not do:
- No overlay UI, no logcat scraping, no ADB helpers in-app

How to use:
1. Build and install
   ```bash
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
2. Launch the app and tap "Direct Service Binding"
3. Check `adb logcat` for lines tagged `PelotonMetrics`

Notes:
- Binding is done by action so the service returns the bike binder in `onBind()`
- We use binder `transact` with known transaction codes: 1=getRPM, 2=getPower, 5=getCurrentResistance

Limitations:
- If the tablet build restricts cross-app binding or the bike helper isn’t initialized, logs will show `alive=false` or null metrics
- Signature-only permissions are not requested; this relies on exported service behavior
