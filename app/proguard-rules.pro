# R8 rules for release builds (code and resource shrinking). Most libraries bring their own rules
# (AndroidX, Compose, kotlinx.serialization, OkHttp, and the Anthropic SDK, whose rules cover its use of
# Jackson); only what they miss is here.

# Tesseract4Android ships no rules, and its native code finds the fields and methods of these classes by
# name (the native handle, progress callbacks), so keep them exactly as they are.
-keep class com.googlecode.tesseract.android.** { *; }

# OpenTelemetry (a dependency of the Anthropic SDK) refers to AutoValue's annotation, which is only used
# when compiling it and isn't shipped.
-dontwarn com.google.auto.value.AutoValue

# Readable stack traces: keep line numbers (build/outputs/mapping/release/mapping.txt maps the shortened
# names back; keep it with each published APK).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
