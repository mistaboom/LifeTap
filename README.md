# LifeTap

An offline Android life counter for two to six people sharing a phone. Each player gets a colored slice of the screen. The phone can stay flat on the table while each person reads their own total.

## Set up a table

- Use **+** and **−** on any life total to step through **20, 25, 30, 40, and 60** for the whole table. These buttons stay visible throughout setup.
- Tap the rotation arrow for a 45° turn. Drag the arrow around the number for 15° steps.
- Drag a dividing line or its buttons to resize the slices. The line snaps into place. With two seats, the whole dividing line rotates together.
- Tap **+** on a divider to insert a seat. **−** immediately removes the seat clockwise from that divider. The dividers rebalance and each remaining seat keeps its manually chosen orientation.
- Each number follows the center of its slice. The crown and counters sit together near the central corner. On a straight edge, they use the nearest available space beside the center.
- Use the buttons beside a crown to add or remove commanders. Partners belong to that seat. Tapping the last crown or its minus opens a confirmation ring. The green check removes all commanders, damage and tax for the table. The red × cancels.
- Tap **Start** to lock the layout and roll for first player. Each seat gets a different d20 value. The highest roll gets a **FIRST** badge and an outline that follows the screen corners. Tap during the animation to reveal the result early. The result stays visible, even after reopening the app, until someone taps to dismiss it. That tap leaves life totals unchanged.

## Play

Tap above your total to gain one life or below it to lose one. Directions follow your number’s orientation. Hold to change life by ten repeatedly. Zero and negative totals stay editable.

Drag a crown onto a recipient to record commander combat damage. While dragging, each seat shows the damage it has taken from that commander. Tap a crown to track casts, check tax, or correct a damage total.

Tap the stacked layers to add, pin, or adjust counters. The app saves the current table locally and keeps the screen awake while open.

Tap the center button to expand the radial menu. Totals and controls move aside as each ring opens. The selected icon stays bright and the other actions dim. The center **×** and Android Back close one ring at a time. Tap outside to close both.

- **Dice** offers d2, d4, d6, d8, d10, d12, d20 and d100. Tap a die to replace its label with the result. Tap again to reroll. Each result stays until you close the dice ring. An underline marks the bottom of numbers that can be misread upside down.
- **Restart** resets life, counters, commander damage and tax, then rolls for first player again.
- **Pencil** returns to setup with the current game intact. Editing the same seats keeps the original opening roll.
- **Menu** is reserved for future settings.

Restart and Pencil both ask for confirmation on the outer ring. Tap the green check to proceed or the red × to cancel.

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
- `SeatPlacement` arranges each seat. `TableLayout` shares the resulting positions across drawing, touch handling, and accessibility.
- `LifeTapTheme` defines the table palette, typography, dialog styles, and control surfaces. Change `LifeTapTheme.Pill.darkness` to darken or lighten the shared pills. `TableMetrics` holds dimensions shared by the renderer and the Android-independent layout code.
- `TableCommands` maps taps, holds, and drags to game updates or editor requests. It runs without an Android device.
- `TableView` handles Android pointers, timing, and haptics. `TablePainter` renders the board.
- `RadialMenu` manages the rings, their animation and temporary dice results. `TableMotion` presents the opening roll. Only the final opening roll is saved.
- `TableDialog` routes requests to the Compose editors in `dialog`, which share input controls.
- `MainActivity` owns the current game. `GameStore` reads and writes the local save.

To add a standard numeric tracker, add a definition in `CounterCatalog`. The picker, badge, editor, and save format already support it. Keep existing keys stable because saved games reference them. Custom counters use the same controls.

The JVM tests cover game rules, geometry, dialogs, and gestures. The rendering test writes setup and gameplay previews to `app/build/reports/table-preview/`.
