# Image Converter

Android (Kotlin + Jetpack Compose + Material 3) batch image converter, inspired by [T8RIN/ImageToolbox](https://github.com/T8RIN/ImageToolbox).

- Pick many images at once (or share them into the app from the gallery) and convert in one go
- Output: JPEG, PNG, WebP (lossy / lossless), AVIF, HEIC, JPEG XL, BMP, TIFF, ICO (multi-size), QOI, PDF (one per image or merged)
- Input: anything Android can decode, plus AVIF / HEIC / JPEG XL through native codecs
- Quality slider, max side length, save to Pictures/ImageConverter or a folder you choose, share results
- Material 3 with dynamic colour, light/dark, English + Vietnamese

## Build

GitHub Actions builds a debug APK on every push to `main` (Actions → Build APK → artifact).

Locally: open in Android Studio, or run `gradle assembleDebug` (Gradle 8.11+, JDK 17).
Run `gradle wrapper --gradle-version 8.11.1` once if you want a `gradlew` script.

All AVIF / HEIC / JPEG XL calls are isolated in `core/NativeCodecs.kt`.
