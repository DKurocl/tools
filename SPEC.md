# Tools: product and design spec

The owner's measuring and sensor tools for his Pixel 10 Pro XL, in one app. This file says what the
app is. [PLAN.md](PLAN.md) says in what order to build it and how each step is proven.

UI text is English. Never put U+2013 or U+2014 in any file, string or commit message; use a plain
hyphen.

## 1. Product

Tools gathers the instruments a phone can be: a tape measure, a level, a compass, a sound meter, a
light meter, a metal detector, a magnifier and a torch with brightness. Each opens instantly, uses
its sensor only while on screen, and closes it the moment you leave.

- Name **Tools**, package `ua.olex.tools`, repository `DKurocl/tools`.
- minSdk and targetSdk per the pixel-apk skill, arm64-v8a only.
- Releases `tools-v<versionCode>`, signed with the owner key, Obtainium (`^tools-`).
- No analytics, accounts, backend, ads or network permission.
- **No thermometer**: the Pixel's infrared sensor is protected by
  `com.google.sensor.permission.FAR_INFRARED_TEMPERATURE` (`signature|preinstalled`, defined by
  `com.android.pixeldisplayservice`, checked on the owner's phone with `pm list permissions -f`).
  A sideloaded app cannot get it. Do not try to work around it.

## 2. Tools

Every tool states its accuracy honestly in one line under its reading.

| Tool | How | Details |
|---|---|---|
| **Measure** | ARCore with Depth | Tap points on surfaces: distance, chain of segments, height (point to floor), area of a polygon on a plane. cm or in. Save a photo with the measurements drawn on it to Pictures/Tools. If ARCore is missing or unsupported, say so and offer the Play Store page of "Google Play Services for AR". |
| **Level** | game rotation vector / gravity | Flat: bubble in a circle. Edge: bar with degrees. Calibrate on a known flat surface (stored offset). Haptic tick at exactly 0°, hold reading. |
| **Angle** | gravity | Inclinometer: angle of the phone's edge, relative mode (set zero, measure the difference). |
| **Compass** | rotation vector + magnetic field | Heading, cardinal letter, true north with declination from `GeomagneticField` when the owner allows approximate location (optional; magnetic north otherwise). Accuracy state from the sensor and the figure-eight calibration hint when it is low. |
| **Sound** | `AudioRecord` with `UNPROCESSED` source when supported | dB(A) with A-weighting, current, average, max, 60 s graph. Phone microphones are not calibrated: show "Approximate" and a calibration offset in settings. Microphone permission asked only here. |
| **Light** | `TYPE_LIGHT` | Lux, average and max, a few reference values (office 500 lx, daylight 10,000+ lx). |
| **Metal** | magnetic field magnitude | µT with a baseline set on open, needle and a tone and haptic that rise with the difference. |
| **Magnifier** | CameraX | Up to the camera's max zoom, torch toggle, freeze frame, high-contrast and inverted filters, save the frozen frame. |
| **Torch** | `CameraManager.turnOnTorchWithStrengthLevel` | Brightness slider in the device's real steps, SOS. Also as a Quick Settings tile with brightness on long press. |
| **Sensors** | `SensorManager.getSensorList` | Every sensor with vendor, type, range, resolution, power and live values: a diagnostic page. |

## 3. Screens and design

Home is a grid of tool tiles (two columns, large symbols, family colours by tool group: measure,
orientation, sound and light, camera). Tap opens the tool full screen; predictive back returns.
Recently used tools first after the first week, as a quiet reorder, never while the grid is visible.

Exactly the family style in [docs/FAMILY-STYLE.md](docs/FAMILY-STYLE.md). Reuse DKurocl/music code:
`Family.kt`, `Symbols.kt`, `MotionGlyph.kt` (each tile's symbol plays its own gesture when opened),
`Theme.kt`, `SplashHandoff.kt`, haptics. Readings use rolling digits (`RollingText` from DKurocl/earbuds).

Every state designed: sensor missing, low accuracy, permission denied, ARCore missing, camera busy.

## 4. Battery rules

- A sensor, the microphone or the camera is registered only while its tool is on screen, at the
  lowest rate that keeps the reading smooth (UI rate, never fastest), and released in `onPause`.
- Nothing runs in the background. No services except the torch tile, which only switches the torch.
- Readings are drawn in the draw phase; the Compose tree does not recompose per sensor event.
