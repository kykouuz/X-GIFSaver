# AGENTS.md

Android app (Kotlin + Jetpack Compose, minSdk 29) that saves X GIFs as .gif files. Read `GLOSSARY.md` for the domain terms and `docs/adr/` for the key decisions.

## Commands (Windows, PowerShell)

- JAVA_HOME in this environment points to an invalid path; set `$env:JAVA_HOME='D:\java'` (JDK 21) first.
- Unit tests: `.\gradlew.bat :app:testDebugUnitTest`
- Build the APK: `.\gradlew.bat :app:assembleDebug`
- Native gifski library: `.\native\build.ps1` (needs rustup + cargo-ndk; see `native/README.md`). Its output in `app/src/main/jniLibs/` is git-ignored.
- Run gradle through PowerShell, not the w64devkit bash: the bash `gradlew` rejects JAVA_HOME because it looks for `java` without `.exe`.

## Layout

- `lookup/`: post ID parsing, syndication token, Syndication + FxTwitter clients. Real response fixtures are in `app/src/test/resources/fixtures/`.
- `encode/`: `FramePlan` (GIF timing rules), `Mp4Frames` (MediaCodec decoding), `GifskiEncoder` (JNI), `GifMaker` (the pipeline).
- `save/`: MediaStore publishing, history, the job queue and its foreground service.
- `native/gifski-jni/`: the Rust JNI bridge.

## Notes

- X endpoints need a User-Agent header (an empty one gets 400/401).
- On-device behaviour (decoding, colour conversion, gifski) has no automated tests yet; no emulator is installed here.
