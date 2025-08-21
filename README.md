# PelOverlay

A quick POC android foreground app to connect to the Peloton bike's sensors (runs on the peloton tablet) w/o needing to be in a workout. I was originally going to build out the overlay and a background service, but it turns out I was able to fix [grupetto](https://github.com/selalipop/grupetto), which already had a working solution.

I wanted to be able to work out on my Peloton bike while watching youtube / waiting for my AI training to finish and I couldn't find a good solution.

Don't use this, use [grupetto](https://github.com/selalipop/grupetto) (I made [a PR](https://github.com/selalipop/grupetto/pull/10) there with the relevant code to get sensor data working.)

## Implemented
- Binds to `com.onepeloton.affernetservice` using action `com.onepeloton.affernetservice.IBikeInterface` or `com.onepeloton.affernetservice.IV1Interface`
- Periodically logs binder alive and selected metrics (RPM, Power, Resistance) using direct binder transact
- Runs as a foreground service (`MetricsLoggerService`)

## Not yet implemented
- No overlay UI, no logcat scraping, no ADB helpers in-app

How to use:
1. Build and install
   ```bash
   ./build_and_deploy.sh
   ```
2. Launch the app and tap "Direct Service Binding"
3. Check `adb logcat` for lines tagged `PELOVERLAY`, I couldn't get this working exactly but had some success with `pidcat -a` to actually see the logs

Notes:
- Binding is done by action so the service returns the bike binder in `onBind()`
- We use binder `transact` with known transaction codes: 1=getRPM, 2=getPower, 5=getCurrentResistance

## LICENSE and DISCLAIMER

This project is not affiliated with Peloton Interactive, Inc. or any of its subsidiaries. This project is for educational and informational purposes only.

The code is hereby released into the public domain.
