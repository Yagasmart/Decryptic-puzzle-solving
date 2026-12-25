# Decryptic

Solve cryptic (and regular) crosswords from a picture, on an Android phone, tablet or Android TV.

Take a screenshot or photo of a crossword page, and Decryptic finds the grid, works out the numbering,
reads the clue text, and lets you solve it on screen. It's built for Hebrew puzzles
(right-to-left, such as "תרתי משמע") and also handles left-to-right ones.

The app is in Hebrew by default, whatever the device language; English can be chosen in *Settings*.

## How it works

1. **Load a picture.** On a phone: *Choose a picture*, *Browse files*, or share a screenshot to
   Decryptic from any app. On a TV: *Send from phone*, which shows a QR code and a local address. Open
   it on a phone on the same Wi-Fi network and upload the picture (the same page can also store the
   API key, so you don't have to type it with the remote). Once the picture is sent, the page offers
   *Close this page*. Browsers let a page close itself only in some cases (in-app viewers, say); where
   it can't, the page says to use the phone's Back button instead.
2. **Find the grid.** The grid is found on the device (no network needed): large connected structures
   that are framed on all four sides are candidates, best first. If the page has several puzzles, use
   *Another grid*, or drag the frame (on a TV: select the picture, press OK to pick an edge, and move
   it with the arrows).
3. **Check the grid.** "תרתי משמע" uses the same 11×11 grid every week, so a detected grid that matches
   it (a few misread cells at most) is used exactly, and the app goes straight from the picture to
   solving, without the framing and grid-check screens. Other grids: rows and columns are
   counted from the regular spacing of the grid lines, and a cell is a block when its middle is mostly
   dark. Black cells are tinted red over the picture, with
   the computed numbers in blue next to the printed ones. Tap a cell to fix it, change the size, or
   switch between right-to-left and left-to-right.
4. **Read the clues.** The puzzle opens for solving right away, and the clues are read in the background
   ("Reading the clues from the picture…" shows until they arrive, usually a few seconds). There's no
   separate step to check them: an unclear clue can be compared with the picture and fixed while solving
   (see *Solve*). If the app is closed before the clues are read, they're read when the puzzle is next
   opened. Two ways to read them:
   - **On the device (default, free, offline).** The clues follow the page's fixed layout: the across
     clues are in the column right of the grid, and the down clues continue below them and then in the
     two columns under the grid, down to the dotted separator line. Each column is read with
     Tesseract's Hebrew model (coloured banners painted out), split at the "מאוזן"/"מאונך" headings and
     at each numbered clue, and matched to the grid's entries in order, using each printed length such
     as "(4,3)" as a check. OCR often drops the first digit of "11." or "20.", so the printed numbers
     aren't trusted. On two full-size screenshots (#2238, #2239) this filed all 24 clues correctly
     with every length right, and got 21 and 22 exactly right; the misses were single look-alike
     letters (ד/ר, ב/נ) and a "1,500?". About 3.5 s on the emulator; expect longer on a TV box. Each
     line's position on the page is kept, so every clue can be shown as printed.
   - **With Claude.** With an Anthropic API key (Settings), Claude (`claude-sonnet-5-5`) transcribes
     the clues of *that* puzzle from the whole page, matched to the grid's numbered entries, and reads
     the title printed above the grid, which becomes the puzzle's name. Each read costs roughly
     3–5 US cents. If it fails (no network, say), the clues are read on the device instead. Claude
     doesn't say where each clue is printed, so for these puzzles *Original* opens the whole page.

   Without a text title, the puzzle is named with a picture of the title printed above the grid, or by
   date when there's no printed title.
5. **Solve.**
   - Tapping a cell selects an entry. When the cell belongs to both an across and a down entry, you
     get the one that isn't solved yet, or the across (horizontal) one when both or neither are.
     Tapping another cell of the entry that's already selected only moves the cursor.
   - Double-tap a cell to switch between its across and down entries.
   - **On a TV remote:** the keyboard always keeps the focus, and everything else on screen follows the
     grid's cursor. There are two modes, named in a line above the keyboard:
     - **Viewing** (to start with): the arrows move the cursor around the grid (the selected entry,
       clue bar and clue list follow it), and OK switches to typing. The letters are dimmed.
     - **Typing:** the arrows move between the keys (up and down to the key above or below on screen),
       and OK presses the highlighted key. Typing starts again on the last letter used. Once the clue
       is filled, it's back to viewing, with the cursor on the next clue (see *Typing moves on* below).
     The first key of the bottom row (*הקלדה* / *תצוגה*) switches modes, and Back returns from typing to
     viewing; while viewing, Back leaves the puzzle. ⇄ switches across/down.
   - The selected entry is highlighted and its clue is shown above the grid; the clue list follows
     along.
   - **The keyboard's bottom row:** on a TV the mode key, then *בתמונה* (Original), 🔍, ✎ and ⓘ
     (*בתמונה* and 🔍 only when the puzzle's picture was kept).
   - **Unclear clue?** *בתמונה* swaps the clue bar's text, as read, for the clue as printed, cut from
     the picture, and stays on while you move between clues. A clue that wasn't read at all is shown
     approximately: the stretch of print between the clues around it. ✎ fixes a clue's text, with the
     printed clue shown above the fields to copy from, 🔍 shows the whole page, and ⓘ the how-to guide.
     After reading, the app says if some clues were missed, and the how-to guide (shown once) mentions
     this too.
   - Typing a clue fix starts in Hebrew. On a phone, the system keyboard is asked to open in Hebrew and
     can switch to English as usual. TV keyboards often have no Hebrew, so on a TV the fix opens a
     built-in keyboard with Hebrew letters (finals included), digits and the punctuation clues use;
     *EN* switches it to English (⇧ for a capital) and *עב* back. In this dialog the arrows move
     between its keys and fields: choose a field with OK, type, then *שמירה*.
   - **Typing moves on:** after each letter the cursor goes to the clue's next empty cell, skipping
     cells already filled (and back to an empty cell earlier in the clue, if there's none after). Once the
     clue has no empty cell, it goes on to the next clue that still has one, in clue-list order (across,
     then down, then round again), on its first empty cell. With the whole grid filled, it stays put.
   - Type with the built-in keyboard (Hebrew or QWERTY to match the puzzle), a hardware keyboard, or
     the remote. As in printed Hebrew crosswords, final letters (ך ם ן ף ץ) are written in their regular
     form (כ מ נ פ צ), so the keyboard leaves them out. ⇄ also switches direction, and on a phone
     ‹ › step through the clues. Progress is saved automatically.
   - Filling the last empty cell sets off confetti and a "כל הכבוד!" for a few seconds. The app doesn't
     know the answers, so a full grid counts as solved. Opening a finished puzzle doesn't repeat it, and
     with animations turned off in the system settings, only the message shows.

## Build and run

The Gradle setup matches AshdodTV: Gradle 9.2.1, Android Gradle Plugin 8.13.2, Kotlin 2.2.21, the same
Gradle properties, SDK 35, Compose BOM 2024.12.01, a Gradle daemon on JDK 25
(`gradle/gradle-daemon-jvm.properties`), and the OneDrive build-folder redirect. Android Studio's bundled
JDK is all you need.

**From Android Studio:** open the folder, pick your TV as the target device, and run **app**.

**From the command line:**

```powershell
.\gradlew :app:assembleRelease
adb connect <tv-ip>:5555
adb install -r app\build\outputs\apk\release\app-release.apk
```

Inside OneDrive, build output goes to `%LOCALAPPDATA%\GradleBuilds\Decryptic\...` (see the root
`build.gradle.kts`).

Debug and release builds are both signed with the sideload key in `keystore/` (SHA-1
`F8:49:C9:93:24:8A:F8:1D:95:7C:DE:47:85:7E:3C:5E:DF:DA:67:43`), so any build can update a copy that's
already installed. The key is for sideloading only, not for an app store. The single APK installs on
phones, tablets and Android TV (it has a Leanback launcher entry and a TV banner). It needs Android 8.0
or later (minSdk 26, for the date/time APIs the Anthropic SDK uses), where AshdodTV goes down to 6.0.

### API key

Create a key at [console.anthropic.com](https://console.anthropic.com) and paste it in *Settings*, or,
on a TV, on the *Send from phone* page. The key is stored only in the app's private storage. Pictures
are sent to the Anthropic API only when the clues are read; each read is a single request with two
images (the page and the grid crop). If a safety filter declines a request, the API is asked to retry
it on a fallback model.

## Tests

```powershell
.\gradlew :app:testDebugUnitTest
```

Unlike AshdodTV, the tests run on Android Studio's JDK 25: this project uses Robolectric 4.18, which
supports it.

- `GridTest`, `SolveStateTest`: right-to-left numbering, and the tap, double-tap, typing and arrow-key
  rules.
- `GridDetectorTest`: grid finding and reading on synthetic newspaper pages (several sizes, loose crops,
  low resolution).
- `TitleStripTest`, `ClueColumnsTest`: finding the printed title and the clue columns around the grid.
- `OcrClueParserTest`: turning OCR text (with typical OCR flaws) into clues filed under the right entries,
  and noting where each is printed (one box per column).
- `ClueSpotTest`: where a clue is shown as printed, including clues that weren't read.
- `OriginalClueTest`: *Original* on the clue bar shows the printed clue, and the TV fix dialog shows it too.
  (The phone fix dialog isn't covered: under Robolectric any dialog with a text field never goes idle.)
- `ClueReaderTest`: the Claude request and the parsing of its answer (no network).
- `UploadServerTest`: the "send from phone" server on a real socket, and the page's close button.
- `CelebrationTest`: confetti when the last cell is filled, gone a few seconds later, and none when a
  finished puzzle is opened.
- `TvNavigationTest`: with a remote, the keyboard keeps the focus. Viewing, the arrows move the grid's
  cursor and OK starts typing; typing, they move between keys (to the key above or below on screen)
  and OK types; Back returns to viewing.
- `TextEntryTest`: the TV text keyboard types Hebrew by default, switches to English, and saves each
  field.
- `PhoneSolveScreenTest`, `TvSolveScreenTest`, `PhoneScreensTest`, `TvScreensTest` and their Hebrew
  (right-to-left) counterparts: Robolectric tests that tap the rendered grid and write screenshots of
  every screen, at phone and TV sizes, to `app/build/screenshots/`.

To also check detection on a real picture (newspaper pages aren't committed), convert it to raw 8-bit
grey, name it `<anything>_<width>x<height>.gray`, and point `DECRYPTIC_SAMPLE_GRAY` at it. Optionally
set `DECRYPTIC_SAMPLE_PATTERN` to the expected rows, comma-separated, with `#` for blocks and `.` for
white cells.

## Project layout

| Path | What's there |
|---|---|
| `model/` | `Grid` (numbering, entries), `Puzzle` (saved data), `SolveState` (selection and typing rules) |
| `imaging/` | `GridDetector` and `LumaImage` (plain Kotlin, unit tested), `Images` (Android decoding/encoding) |
| `claude/ClueReader.kt` | The Claude API call that reads the clues |
| `server/UploadServer.kt` | The small web server behind *Send from phone* |
| `data/` | Puzzle files and settings |
| `ui/` | Jetpack Compose screens: home, receive, crop, grid check, clues, solve, settings |

## Limitations

- Photos taken at an angle aren't straightened; the grid lines need to be roughly horizontal and
  vertical. Screenshots and flat scans work best.
- There is no answer checking: the app doesn't know the solutions.

## Third-party data

On-device OCR uses [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) (Apache-2.0)
and the Hebrew model `heb.traineddata` from [tessdata_best](https://github.com/tesseract-ocr/tessdata_best)
(Apache-2.0), bundled in `app/src/main/assets/tessdata/`.
