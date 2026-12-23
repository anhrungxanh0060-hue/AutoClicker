# Auto Clicker Macro

A native Android Studio project for creating and running user-defined screen
gesture macros. It does not require root and only dispatches gestures after the
user explicitly selects **Run**.

## Included

- Tap, long-press, swipe, and wait steps.
- Fixed repeat count, up to 1,000 runs; up to 500 steps per macro.
- A floating target marker and compact floating controls, implemented with the
  Android Accessibility overlay window type.
- Macro persistence in app-private storage, plus JSON import/export using the
  Android document picker.
- Screen positions stored as percentages so macros are not tied to one display
  resolution.

## Build and use

1. Open this directory in Android Studio and let it sync the Gradle project.
2. Build and install the `app` configuration on an Android device (API 24+).
3. Open the app and enable **Auto Clicker Macro** under Android Accessibility
   settings.
4. Create steps or show the floating controls. Drag the `＋` marker to position
   taps and holds; the floating swipe step moves upward from the marker.
5. Press **Run** when the target app is ready. Use **Stop** or the floating
   **Hide** control to stop the macro or dismiss the controls.

The floating controls add tap/hold/wait and a default upward swipe. Use the
editor for custom coordinates, swipe endpoints, and durations.

## Not included in this starter version

Image matching, OCR/text detection, conditional steps, value extraction,
time-bounded or condition-based loops, random delays/offsets, and nested
groups are not implemented. Accessibility is configured without window-content
retrieval, so this app does not inspect text or images from other apps.
