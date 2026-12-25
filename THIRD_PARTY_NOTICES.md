# Third-party notices

Decryptic's own code is not open source (see the [README](README.md#license)). The app includes the
following third-party software and data, each under its own license.

| Component | Used for | License |
|---|---|---|
| [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) | On-device OCR (Android wrapper) | Apache-2.0 |
| [Tesseract OCR](https://github.com/tesseract-ocr/tesseract) (bundled in Tesseract4Android) | OCR engine | Apache-2.0 |
| [Leptonica](http://www.leptonica.org/), [libjpeg-turbo](https://libjpeg-turbo.org/), [libpng](http://www.libpng.org/) (bundled in Tesseract4Android) | Image handling for OCR | BSD-style / IJG / libpng licenses |
| [tessdata_best `heb.traineddata`](https://github.com/tesseract-ocr/tessdata_best) | Hebrew OCR model (`app/src/main/assets/tessdata/`) | Apache-2.0 |
| [Anthropic Java SDK](https://github.com/anthropics/anthropic-sdk-java) | Reading clues with Claude (optional) | MIT |
| [OkHttp](https://github.com/square/okhttp), [Jackson](https://github.com/FasterXML/jackson) (used by the Anthropic SDK) | HTTP and JSON | Apache-2.0 |
| [ZXing](https://github.com/zxing/zxing) | QR code on *Send from phone* | Apache-2.0 |
| [Kotlin](https://kotlinlang.org/), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines), [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) | Language and libraries | Apache-2.0 |
| [AndroidX and Jetpack Compose](https://developer.android.com/jetpack/androidx) | UI and platform libraries | Apache-2.0 |

The full license texts are on each project's page linked above. The Apache License 2.0 is at
https://www.apache.org/licenses/LICENSE-2.0 and the MIT License at https://opensource.org/license/mit.
