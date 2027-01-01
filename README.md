# Decryptic

<div dir="rtl">

**פותרים תשבץ היגיון מצילום מסך, בטלפון או בטלוויזיה.** מצלמים את דף התשבץ (למשל "תרתי משמע"),
והאפליקציה מוצאת את התבנית, קוראת את ההגדרות ומאפשרת לפתור על המסך: במגע בטלפון, או בשלט של
Android TV. האפליקציה בעברית, עם אפשרות לאנגלית.

**[הורדת האפליקציה (APK)](https://github.com/Yagasmart/Decryptic-puzzle-solving/releases/latest/download/Decryptic.apk)**:
Android 8.0 ומעלה, לטלפונים, לטאבלטים ול-Android TV.

</div>

Solve Hebrew cryptic crosswords, such as "תרתי משמע", from a screenshot, on an Android phone, tablet or
Android TV. Decryptic finds the grid, reads the clues, and lets you solve on screen, by touch or with a
TV remote. It handles left-to-right puzzles too.

**[Download Decryptic.apk](https://github.com/Yagasmart/Decryptic-puzzle-solving/releases/latest/download/Decryptic.apk)**:
Android 8.0 or later, one APK for phones, tablets and Android TV.

## Features

- **From a picture to a puzzle in seconds.** The grid and its numbering are worked out on the device.
  "תרתי משמע"'s weekly 11×11 grid is recognised exactly, and the puzzle opens straight away.
- **Clues read for you.** By default this runs on the device with Tesseract OCR: free, offline and
  private. With your own Anthropic API key, Claude can read them instead, more accurately.
- **Every clue as printed, too.** Under the text that was read, you always see the clue cut from your
  picture, so a misread letter never gets in the way.
- **Made for the TV, too.** Send the picture from your phone by scanning a QR code, then solve with
  the remote. The arrows move around the grid, and OK switches to typing on the on-screen keyboard.
- **Typing that keeps up.** Filled cells are skipped, and a finished clue moves you on to the next
  unfinished one. Progress saves automatically, and a full grid gets confetti.
- **Hebrew first.** The app is in Hebrew (English is in Settings), with right-to-left numbering. Final
  letters go in the grid in their regular form, as in print.

## Install

The APK isn't in an app store, so Android asks you to allow installing it ("sideloading").

**Phone or tablet**

1. On the device, open the
   [download link](https://github.com/Yagasmart/Decryptic-puzzle-solving/releases/latest/download/Decryptic.apk).
2. Open the downloaded file. If Android asks, allow your browser (or Files app) to *install unknown
   apps*, then tap *Install*.

**Android TV**, any of:

- **From a computer** with [adb](https://developer.android.com/tools/adb): turn on *Developer options*
  and network (or USB) debugging on the TV, then run:

  ```
  adb connect <tv-ip>:5555
  adb install Decryptic.apk
  ```

- **With a downloader app** on the TV (for example *Downloader*): enter the download link above, then
  allow that app to install unknown apps when asked.
- **With a "send files to TV" app** from your phone, then open the file on the TV.

Decryptic then shows up in the TV's apps row.

**Updates:** install a newer APK over the old one. Your puzzles are kept.

**Check the download (optional):** release APKs are signed with Decryptic's own key. To verify, run
`apksigner verify --print-certs Decryptic.apk`; the certificate's SHA-256 digest should be:

```
2c5d856c11083ae37fbd3a716b87f8a6cfc82750238b0a70df959ea97623a7bc
```

## Using Decryptic

1. **Get the puzzle as a picture.** A screenshot of the page works best. A photo works too if it's
   flat and straight-on.
2. **Load it:**
   - **On a phone:** *Choose a picture*, *Browse files*, or share the picture to Decryptic from any app.
   - **On a TV:** choose *Send from phone* and scan the QR code with a phone on the same Wi-Fi. Pick
     the picture and send it; the page then offers to close itself.
3. **Solve.** The puzzle opens right away, and the clues appear a few seconds later as they're read.
   - **Touch:** tap a cell to choose its clue, or double-tap to switch between across and down. Type on
     the keyboard at the bottom, and use ‹ › next to the clue to step through the clues.
   - **TV remote:** there are two modes, named in a line above the keyboard.
     - *Viewing* (the default): the arrows move around the grid, and OK switches to typing.
     - *Typing:* the arrows move between keys, and OK types the highlighted letter. The *תצוגה* key or
       Back returns to viewing; filling a clue does too.
     - In viewing mode, Back leaves the puzzle.
   - **Moving on:** after each letter the cursor goes to the clue's next empty cell. Once the clue is
     full, it goes to the next clue that isn't.
   - **The clue** is always in view: its text as read and, under it, the clue as printed in your
     picture. For a clue that couldn't be read, you see the part of the page it's printed in.
   - **The how-to guide** is behind ⓘ: in the top bar on a phone, and on the keyboard's bottom row on a
     TV, next to the mode key.
4. **Other puzzles** go through two quick checks first: framing the grid, then checking its cells. On a
   TV, you move the frame with the remote.

### Reading clues with Claude (optional)

For more accurate clue reading, paste an [Anthropic API key](https://console.anthropic.com) into
*Settings*. On a TV you can paste it on the *Send from phone* page instead of typing it with the
remote.

- **Cost:** each puzzle is one request to Claude (`claude-sonnet-5-5`), about 3–5 US cents, billed
  to your Anthropic account.
- **Title:** Claude also reads the puzzle's printed title as text.
- **Fallback:** if a request fails, the clues are read on the device instead.
- **Text only:** Claude doesn't say where each clue is on the page, so these puzzles show the clues' text
  without the printed version.

## Privacy

- **No account, ads or analytics.** Your puzzles and progress stay in the app's private storage on
  your device.
- ***Send from phone*** runs a small web page on your local network, only while that screen is open.
  The page's address includes a random code.
- **What reaches Anthropic:** pictures go to the Anthropic API only if you add an API key, and only
  when the clues are read. Each read sends the page and a crop of the grid. Your key stays in the app's
  private storage.
- **Permissions:** the app asks only for network access, for the local page and for Claude.

## Limitations

- **Layout:** on-device clue reading is tuned to the "תרתי משמע" layout: clues around the grid, under
  "מאוזן" and "מאונך" headings. For other layouts, use Claude.
- **Photos:** pictures taken at an angle aren't straightened. The grid lines need to be roughly
  horizontal and vertical.
- **No answer checking:** the app doesn't know the solutions, so a full grid counts as solved.
- **TV remote:** it needs arrows, OK and Back.

## Building from source

You need [Android Studio](https://developer.android.com/studio); its bundled JDK is enough. The build
uses Gradle 9.2.1, Android Gradle Plugin 8.13.2, Kotlin 2.2.21, Jetpack Compose and SDK 35, with
minSdk 26.

```
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # unit and screenshot tests
```

Or open the folder in Android Studio and run **app** on a phone, TV or emulator.

**Signing:** no signing key is in the repo. On a fresh clone, debug builds use Android's own debug key,
and release builds come out unsigned. Two optional files, both git-ignored, add keys; keep them and the
keys private and backed up.

- **`release.properties`** in the project root: the private key published APKs are signed with, so
  nobody else can sign an update to them. With it, run `./gradlew :app:assembleRelease`.

  ```
  storeFile=C:/path/to/release.jks
  storePassword=…
  keyAlias=…
  keyPassword=…
  ```

- **`keystore/sideload.properties`**: an optional development key, in the same format (its `storeFile`
  can be relative to the project, e.g. `keystore/dev.jks`). Debug builds from any of your machines then
  share one key, so they update an installed copy in place. Release builds use it when there's no
  `release.properties`.

**Shrinking:** release builds go through R8, which drops unused code and resources. That leaves about a
third of the size: almost all of what remains is Tesseract's native libraries, one set per processor
type.

- Most libraries bring their own keep rules; `app/proguard-rules.pro` adds the rest (Tesseract4Android,
  whose native code reaches into its Java classes by name).
- R8 shortens class names. Keep `app/build/outputs/mapping/release/mapping.txt` from each published
  build to read its stack traces.

**Publishing a release:**

1. Raise `versionCode` (and `versionName`) in `app/build.gradle.kts`.
2. Build the release APK, then copy it to `dist/Decryptic.apk` (git-ignored) and its `mapping.txt`
   beside it.
3. Create a GitHub Release and attach it under that exact name, which the download links rely on.

**Opening images:** the still logo and the short animation that follows it are both drawn by
`tools/draw-launch-images.ps1` (Windows PowerShell, no other tools). Change the words or timing there and
run it again.

If the project sits inside a OneDrive folder, build output goes to `%LOCALAPPDATA%\GradleBuilds\` so
that OneDrive's file locks don't break the build (see the root `build.gradle.kts`).

### How it works

- **Grid:** large structures framed on all four sides are grid candidates.
  - Rows and columns are counted from the grid lines' regular spacing. A cell is a block when its
    middle is mostly dark.
  - A grid within a few cells of "תרתי משמע"'s known pattern is snapped to it exactly.
  - Numbering follows the standard rule, read right to left for Hebrew puzzles.
- **Clues on the device:**
  - The columns around the grid are found from the page's fixed layout: the across clues are right of
    the grid, and the down clues are below them and then in two columns under the grid, down to the
    dotted separator.
  - Coloured banners are painted out, and each column is read with
    [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) and the Hebrew
    [tessdata_best](https://github.com/tesseract-ocr/tessdata_best) model.
  - The text is split at the headings and numbers, then matched to the grid's entries in order, using
    printed lengths such as "(4,3)" as checks. OCR often drops digits, so the numbers alone aren't
    trusted.
  - On two full-size screenshots, all 24 clues were filed correctly with every length right, and 21–22
    were letter-perfect.
  - Each OCR line's position is kept, so a clue can be shown as printed.
- **Clues with Claude:** the page and a grid crop go to the Anthropic API with the list of numbered
  entries, and come back as structured output.

### Tests

`./gradlew :app:testDebugUnitTest` runs JVM and [Robolectric](https://robolectric.org) tests:

- grid numbering and the tap, typing and arrow rules (`GridTest`, `SolveStateTest`);
- grid detection on synthetic pages (`GridDetectorTest`), the title and clue columns (`TitleStripTest`,
  `ClueColumnsTest`), and OCR parsing (`OcrClueParserTest`);
- the Claude request and response, with no network (`ClueReaderTest`);
- the upload server on a real socket (`UploadServerTest`);
- TV remote navigation (`TvNavigationTest`);
- screenshots of every screen at phone and TV sizes, in Hebrew and English, written to
  `app/build/screenshots/`.

No newspaper pages are committed. To check detection on a real picture, convert it to raw 8-bit grey
named `<anything>_<width>x<height>.gray` and point `DECRYPTIC_SAMPLE_GRAY` at it.

### Project layout

| Path (under `app/src/main/java/dev/decryptic/`) | What's there |
|---|---|
| `model/` | `Grid` (numbering, entries), `Puzzle` (saved data), `SolveState` (selection and typing rules) |
| `imaging/` | Grid detection, title and clue-column finding, image helpers |
| `ocr/` | On-device clue reading (Tesseract) and parsing |
| `claude/` | Reading the clues with Claude |
| `server/` | The *Send from phone* web server |
| `data/` | Puzzle files and settings |
| `ui/` | Jetpack Compose screens |

## Disclaimer

Decryptic is an independent project, not affiliated with the publishers or setters of the puzzles it
reads. It doesn't include or distribute any puzzles: you load your own copies, and the puzzles remain
the copyright of their authors and publishers.

## License

Copyright © 2026 Yagasmart. All rights reserved.

You're welcome to download and use the app. The source code is published for reference, but no license
is granted to copy, modify or redistribute it.

Decryptic includes third-party software under its own licenses. See
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
