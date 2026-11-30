# Tools: build plan

Build in this order. Do not start a milestone until the previous one's checks pass in CI. Each
milestone ends with a commit; the release happens once, at M5. What the app is: [SPEC.md](SPEC.md).

## Architecture

| Module | Kind | Holds |
|---|---|---|
| `:core:math` | pure Kotlin (JVM) | angle and level maths with calibration, compass smoothing and declination, A-weighting and dB, lux stats, metal baseline, polygon area and AR geometry |
| `:core:sensors` | Android library | lifecycle-bound sensor, microphone, camera and torch sources as flows |
| `:app` | application | Compose UI, ARCore session, tiles |

Rules: every source starts on screen start and stops on screen stop by construction (a lifecycle-bound
flow), so no tool can leak a sensor.

## M0. Scaffold and delivery

- Copy the pixel-apk skill from DKurocl/pixel-apk into `.agents/skills/pixel-apk/`, scaffold with
  `new_app.py`, package `ua.olex.tools`, modules above, owner's pins, ARCore dependency.
- The scaffold already contains the `:family` kit; do not copy parts from other apps.
- CI: build, tests, lint, R8 release, owner-key signing and certificate check, publish `tools-v<versionCode>`.
- Done when: CI publishes a signed APK of the empty home grid.

## M1. Maths

- JVM tests from tables: level and angle with offsets, compass wrap-around and smoothing, A-weighting
  filter against reference frequencies (±0.5 dB), dB from known sine amplitudes, polygon area,
  declination for Khmelnytskyi against NOAA's value.
- Done when: tests pass in under 2 seconds.

## M2. Sensor tools

- Level, Angle, Compass, Light, Metal, Sensors page. Robolectric tests with shadow sensors feeding
  recorded traces; assert readings and that every listener is unregistered after the screen stops.
- Done when: tests pass and renders are reviewed.

## M3. Sound, Torch, Magnifier

- Sound with permission flow; torch with strength levels and the QS tile; magnifier with CameraX.
- Tests: dB pipeline on recorded PCM fixtures; torch level mapping; camera closed after stop.
- Done when: tests pass.

## M4. Measure (ARCore)

- Session, plane and depth hit tests, points, segments, height, area, saved photo, unsupported state.
- Geometry unit-tested in `:core:math`; the AR screen checked on the owner's phone only, so report it
  as "Лише на папері" until the owner confirms.
- Done when: geometry tests pass and the unsupported state renders.

## M5. Polish and release

- Accessibility, large font, landscape, baseline profile, cold start measured, lint clean, no TODO.
- Release `tools-v<versionCode>`.
- Report in Ukrainian: Перевірено, Лише на папері, Не вдалося.
