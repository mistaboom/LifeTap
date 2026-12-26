# LifeTap

An offline Android life counter for two to six people sharing a phone. Each player gets a colored slice of the screen. The phone can stay flat on the table while each person reads their own total.

**[Download LifeTap.apk](https://github.com/mistaboom/LifeTap/releases/latest/download/LifeTap.apk)** for Android 15 or newer. Open the file on your phone to install it. Use the same link for future updates.

If you installed the original `v0.13.0` debug APK, finish your game and record anything you want to keep before switching. Android requires a one-time uninstall, which clears the saved table. Subsequent GitHub builds install over one another.

## Set up a table

- Use **+** and **−** on any life total to step through **20, 25, 30, 40, and 60** for the whole table. These buttons stay visible throughout setup.
- Tap the rotation arrow for a 45° turn. Drag the arrow around the number for 15° steps.
- Drag a dividing line or its buttons to resize the slices. The line snaps into place. With two seats, the whole dividing line rotates together.
- Every divider has the same **+** and **−** actions. Adding a player appends the next seat and theme color. Removing a player drops the last seat and color. The dividers rebalance and the remaining seats keep their manually chosen orientations.
- Each number follows the center of its slice. The crown sits toward the hub and the counters toward the outer edge, along the line through the middle of the slice. They shift when needed to clear other controls, rounded corners, or the camera.
- Use the buttons beside a crown to add or remove commanders. For Two-Headed Giant, use one seat per team and add up to four commanders to each shared life total. At four, **+** dims. **−** removes the last commander added to that seat. Tapping the last crown or its minus opens a confirmation ring. The check removes all commanders, damage and tax for the table. The × cancels.
- Hold **Start** to choose a theme or tap the gear to set preferences before the first game.
- Tap **Start** to lock the layout. By default, each seat rolls a different d20 value facing that player. The highest roll gets a **FIRST** badge and the same inset outline used for commander damage. Tap during the animation to reveal the result early. The result stays visible, even after reopening the app, until someone taps to dismiss it. That tap leaves life totals unchanged.

## Play

Tap above your total to gain one life or below it to lose one. Directions follow your number’s orientation. Hold to change life by ten repeatedly. Starting life does not cap life gains. Zero and negative totals stay editable.

Tap your crown to deal commander damage. The center button shrinks away. The other crowns, counter buttons and regular counters fade out together. A line connects your crown to each receiving life pill, and a matching outline follows the inside of each receiving slice. By default, life totals and damage numbers turn toward you.

- In an **outlined slice**, tap the **−** side to deal one commander damage and subtract one life. Tap the **+** side to restore life and remove damage, down to zero damage. The split follows the displayed life total. Hold either side for tens. The whole slice responds, including the damage flags.
- Tap anywhere in **your unoutlined slice** to finish. Android Back also works. Everyone’s original orientation returns.
- Each damage flag shows the source crown and its running total. While a crown is selected, its flag also shows zero. When you finish, regular counters return and only positive damage totals stay visible beside them.
- To correct a recorded damage total during normal play, tap its flag. The same **+** and **−** ring used for counters opens facing the receiving player. These corrections leave life unchanged. Use the source crown when you want to change both damage and life.
- The second and fourth crowns use inverted colors. Seats with three or four commanders show matching numbers on their crowns and damage flags.
- Hold a crown during normal play to open its existing tax, cast and damage correction controls.

## Counters

- Tap the stacked layers during setup or play. The inner ring faces your seat, with poison at the top and four other common symbols around it. The outer ring holds the remaining symbols and **Aa** for custom names. Tap a symbol to add one and close the ring, or use **Aa** to spell a name and confirm with the check.
- Every counter has its own flag. Tap the icon or number to slide the number into the center. Tap **+** above it or **−** below it, relative to your seat. Hold for tens. Decreasing to zero removes the flag.
- Tap the center number, tap outside the ring, or use Android Back to finish. The number slides back to its icon.
- Adding flags leaves life totals, crowns and the stack button in place. Flags wrap or shrink to fit the available space. Only opening a central ring moves the surrounding controls.

The app saves the current table locally and keeps the screen awake while open. For older saves with more than four commanders per seat, LifeTap keeps the first four and stores a local backup of the original save.

## Table menu

Tap the center button to expand the radial menu. The center stays the same size and each ring adds the same width. Totals and controls move aside as each ring opens. The selected icon stays bright and the other actions dim. The center **×** and Android Back close one ring at a time. Tap outside to close both.

- **Dice** offers d2, d4, d6, d8, d10, d12, d20 and d100. Tap a die to replace its label with the result. Tap again to reroll. Only the last die shows a result. Rolling another die restores the previous label. Closing the ring clears the result. Only the central dice ring underlines results that can be misread upside down. All player-facing numbers stay unmarked.
- **Restart** resets life, counters, commander damage and tax, then rolls for first player again if enabled.
- **Pencil** discards game progress and returns to the configured layout, starting life, partners and starting counters. Older saves lack the original counter configuration, so editing those games keeps their current counter types at zero.
- **Gear** opens Preferences. Tap an icon to switch it on or off. A slash means off. Both options start on and save immediately for future games.
  - **Rotate totals** turns life totals, damage flags and tap directions toward the player dealing commander damage. Turn it off to keep each seat's orientation.
  - **Roll for first** runs the automatic d20 roll on Start and Restart. Turn it off to go straight to play. The Dice menu still works.
- **Paintbrush** opens the theme picker. You can also hold **Start** during setup to choose a theme before the first roll.

Restart and Pencil both ask for confirmation on the outer ring. Tap the check to proceed or the × to cancel. They are green and red in the color themes, and white and gray in Blackout.

## Themes

Each sample shows all six seats in joining order. The background of each swatch is the seat color and the dot is the number color. During setup, the inner ring also shows the starting life total in all six colors.

Tap any sample to apply it immediately. The picker stays open so you can compare themes on your table. A check marks the current choice. Tap outside to finish. LifeTap remembers the theme separately from the game, so changing it keeps every total, counter, and seat in place.

| Theme | Appearance |
| --- | --- |
| Ice | The default. Glacial blues, teal, and periwinkle with a soft frost glow around totals. |
| Fire | A band of warm shades from deep red through orange to gold. |
| Grove | Pale leaf greens with moss, fern, and eucalyptus inks. |
| Dusk | Violet, plum, and rose with soft pink and lilac lettering. |
| Harbor | A split-complementary palette of petrol blue, rose clay, and sand. |
| Cyberpunk | Glowing neon totals on deep violet backgrounds, starting with cyan and hot pink. |
| Solar | Sunflower yellow, orange, and coral with dark lettering. |
| Blackout | White totals on pure black, with gray dividers and controls. The palette picker still shows each theme in its own colors. |

In Blackout, each seat gets a letter from A through F. Match the letter on a damage flag to the source crown. For seats with three or four commanders, the letter includes a commander number, such as A3.

Saved selections of Paper, Fresco, or Sorbet now open in Grove. Arcade and Tide open in Ice, and Ember opens in Fire.

### Adjust the shared styling

- Change `LifeTapTheme.Board.dividerStroke` to make seat lines, divider controls, Start, the hub, expanded menus and editor frames bolder or thinner together. The width is in board dp and stays fixed when a dial scales. Interior separators inherit a fraction of that width and use the same theme color at lower opacity.
- Set `divider` on a `TableTheme` to change the frame color. `actionInk` assigns stable palette colors to menu actions. The stack, rotation arrow and menu icons share `LifeTapTheme.Board.iconStroke`.
- Give a theme a `LifeTapTheme.Glow` to light its totals in their own ink. The radius is a fraction of the fitted text size and opacity runs from 0 to 255. Omit it for flat lettering. Ice uses a wider, softer glow than Cyberpunk.

## Build

Every push to `main` runs the tests and builds the APK on GitHub. The [publish workflow](.github/workflows/publish.yml) signs successful builds with the dedicated repository secrets and posts `LifeTap.apk` to [Releases](https://github.com/mistaboom/LifeTap/releases). The download link above follows the latest release.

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
- `LifeTapTheme` shares the theme catalog, typography and control styles. `TableTheme.kt` defines each palette, surfaces and pill tint. A table with N seats uses the first N palette entries in order. Keep theme IDs stable for saved preferences. `ThemePainter` draws the samples, and `ThemeMaterial` applies the same colors to the Compose editors. `TableMetrics` holds dimensions shared by the renderer and the Android-independent layout code.
- `TableCommands` maps taps, holds, and drags to game updates or editor requests. It runs without an Android device.
- `TableView` handles Android pointers, timing, and haptics. `TablePainter` renders the board.
- `DamageRow` fits counter and commander flags around the fixed seat controls.
- `CommanderMode` handles the temporary crown selection and animation. `CommanderLayout` rotates and fits the linked totals and tap targets.
- `DialRing` positions the targets for every radial menu. `BoardDrawing.drawRings` paints their shared surfaces, dividers and confirmation symbols using `LifeTapTheme.Dial`.
- `CounterDial` defines the seat-facing controls for counters and damage corrections. `CounterPainter` draws the icons, flags and moving number. `CounterIcons` holds the vector artwork.
- `RadialMenu` manages the rings, their animation and the temporary die result. `TableMotion` presents the opening roll. Only the final opening roll is saved.
- `TableDialog` routes requests to the Compose editors in `dialog`, which share input controls.
- `MainActivity` owns the current game. `GameStore` reads and writes the local save.

To add a standard numeric tracker, add a definition in `CounterCatalog`. Choose an existing symbol or supply a vector path in `CounterIcons`. The picker, flags and editor use the catalog automatically. Keep existing keys stable because saved games reference them. Custom counters use the same controls.

The JVM tests cover game rules, geometry, dialogs, and gestures. The rendering test writes setup and gameplay previews to `app/build/reports/table-preview/`.
