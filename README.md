# LifeTap

An offline Android life counter for two to six people sharing a phone. Each player gets a colored slice of the screen. The phone can stay flat on the table while each person reads their own total.

## Set up a table

- Tap any total to set starting life for everyone, change that seat’s color, or recenter its controls.
- Tap the rotation arrow for a 45° turn. Drag the arrow around the number for 15° steps.
- Drag a dividing line or its buttons to resize the slices. The line snaps into place. With two seats, the whole dividing line rotates together.
- Tap **+** or **−** on a divider to insert a seat or choose which adjacent seat to remove. The dividers rebalance and each remaining seat keeps its manually chosen orientation and control offsets.
- Drag a number or a group of tools to reposition it within its slice.
- Use the buttons beside a crown to add or remove commanders. Partners belong to that seat. Removing its final commander turns commanders off for the table after confirmation.
- Tap **Start** to lock the layout.

## Play

Tap above your total to gain one life or below it to lose one. Directions follow your number’s orientation. Hold to change life by ten repeatedly. Zero and negative totals stay editable.

Drag a crown onto a recipient to record commander combat damage. While dragging, each seat shows the damage it has taken from that commander. Tap a crown to track casts, check tax, or correct a damage total.

Tap the stacked layers to add, pin, or adjust counters. The center menu lets you edit the layout or start a fresh game. The app saves the current table locally and keeps the screen awake while open.

## Build

Use JDK 21 and the Android SDK with platform 37.2 and build tools 37.0.0. Set `ANDROID_HOME` or specify `sdk.dir` in your local `local.properties`. The minimum Android version is 15 (API 35).

```sh
./gradlew testDebugUnitTest assembleDebug
./gradlew installDebug
```

On a filesystem without executable permissions, use `bash gradlew` in place of `./gradlew`. Installation requires an authorized device. The debug APK is generated under `app/build/outputs/apk/debug/`.

## Project structure

- `model` contains immutable game state, transitions, and serialization.
- `geometry` handles radial partitions, snapping, and fitting rotated controls into a slice.
- `TableLayout` shares control positions across drawing, touch handling, and accessibility.
- `TableCommands` maps taps, holds, and drags to game updates or editor requests. It runs without an Android device.
- `TableView` handles Android pointers, timing, and haptics. `TablePainter` renders the board.
- `TableDialog` routes requests to the Compose editors in `dialog`, which share input controls.
- `MainActivity` owns the current game. `GameStore` reads and writes the local save.

To add a standard numeric tracker, add a definition in `CounterCatalog`. The picker, badge, editor, and save format already support it. Keep existing keys stable because saved games reference them. Custom counters use the same controls.

The JVM tests cover game rules, geometry, dialogs, and gestures. The rendering test writes setup and gameplay previews to `app/build/reports/table-preview/`.
