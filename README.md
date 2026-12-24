# Bank Shot

<img src="docs/icon.png" width="96" align="right" alt="App icon">

A game of aim and judgment for Android. Each level is a hand-made arena with a few targets, solid walls, angled bumpers, pits and, later on, moving blockers. Drag back from the ball to aim and set the power, then let go. Hit every target within the shot limit to clear the level.

- **Nothing is random.** The physics runs in fixed steps, so the same aim and power always play out exactly the same, on any phone and at any frame rate. Moving blockers start from the same place every time you shoot.
- **The aiming line only shows the first short stretch** of the ball's true path. Planning the bank shots off walls is up to you. A faint grid helps you judge angles.
- Walls send the ball off at the same angle it came in and take a little speed away. Pink bumpers and posts kick it away faster. Dark pits swallow the ball and put it back where you shot from (the shot still counts).
- The ball stays where it stops, and your next shot starts from there.
- **1 to 3 stars** per level: three for clearing in par, two for one shot more, one for using the rest of the limit. Stars and unlocked levels are saved on the phone.
- 32 levels: easy teaching levels first, then bank shots, power control, moving blockers, and tricky multi-bounce levels at the end.
- Hold a finger down while the ball rolls to speed it up. The faded speaker (top left) turns sound off; the faded ⓘ (top right) shows the version and this page.

No ads, no tracking, no accounts, and **no permissions at all** (not even internet).

| Title | Levels | Aiming | Cleared |
|---|---|---|---|
| <img src="docs/title.png" width="200"> | <img src="docs/levels.png" width="200"> | <img src="docs/aim.png" width="200"> | <img src="docs/cleared.png" width="200"> |

## Install

Download `bank-shot-1.0.0.apk` from the [latest release](https://github.com/solutions418/bank-shot/releases/latest) and open it on the phone (allow installing from your browser or file manager when asked). Android 10 or newer.

## Build

```
./gradlew testDebugUnitTest assembleRelease
```

The release APK is signed if `~/.android-keys/bank-shot.properties` exists (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); otherwise it is built unsigned.

`GameTest` runs the rules without Android: it replays a known solution for every level (found by a search over every angle and power) to prove each one can be cleared in par, checks that a shot plays out identically however the frames are split, and checks that wild one-shot attempts almost never clear a level. `ScreenshotTest` uses Robolectric to drive the real screen off-device and writes PNGs to `app/build/screenshots/`.

`tools/Lab.java` is the level-design helper (not part of the app): it draws each level and runs the search that finds the solutions and sets each level's par.

## Licence

GNU General Public License v3.0. See [LICENSE](LICENSE).
