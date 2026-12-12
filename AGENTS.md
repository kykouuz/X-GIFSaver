# AGENTS.md

Android app (Kotlin + Jetpack Compose, minSdk 29) that saves X GIFs as .gif files. Read `GLOSSARY.md` for the domain terms and `docs/adr/` for the key decisions.

## Commands (Windows, PowerShell)

- JAVA_HOME in this environment points to an invalid path; set `$env:JAVA_HOME='D:\java'` (JDK 21) first.
- Unit tests: `.\gradlew.bat :app:testDebugUnitTest`
- Build the APK: `.\gradlew.bat :app:assembleDebug`
- Native gifski library: `.\native\build.ps1` (needs rustup + cargo-ndk; see `native/README.md`). Its output in `app/src/main/jniLibs/` is git-ignored.
  - On this machine Rust lives in `D:\rust`. Set `$env:RUSTUP_HOME='D:\rust\rustup'; $env:CARGO_HOME='D:\rust\cargo'` and put `D:\rust\cargo\bin` on PATH. The host toolchain is `x86_64-pc-windows-gnu` (MSVC isn't installed). `D:\rust\cargo\config.toml` points the host linker at Rust's bundled MinGW, because w64devkit's gcc lacks `libgcc_eh`.
- Device tests (phone over adb): `.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest`, then `adb install -r -t` both APKs and run `adb shell am instrument -w -r io.github.xgifsaver.test/androidx.test.runner.AndroidJUnitRunner`. `connectedDebugAndroidTest` fails here because the vivo phone often rejects the first USB install; just retry `adb install`.
  - Device tests and `Mp4DemuxerTest` need two git-ignored third-party Source MP4s in `app/src/androidTest/assets/` (`Mp4DemuxerTest` skips if they're missing):
    - `Invoke-WebRequest -UserAgent 'X-GIFsaver (Android)' https://video.twimg.com/tweet_video/CtZxeK3VUAAkBjw.mp4 -OutFile app\src\androidTest\assets\takke.mp4` (old ffmpeg-style file)
    - `Invoke-WebRequest -UserAgent 'X-GIFsaver (Android)' https://video.twimg.com/tweet_video/HYw59p1bgAAfKdv.mp4 -OutFile app\src\androidTest\assets\kaede.mp4` (Twitter-vork muxer file that vivo's MediaExtractor rejects)
- Run gradle through PowerShell, not the w64devkit bash: the bash `gradlew` rejects JAVA_HOME because it looks for `java` without `.exe`.

## Layout

- `lookup/`: post ID parsing, syndication token, Syndication + FxTwitter clients. Real response fixtures are in `app/src/test/resources/fixtures/`.
- `encode/`: `FramePlan` (GIF timing rules), `Mp4Demuxer` (our own MP4 parser, see ADR 0003), `Mp4Frames` (MediaCodec decoding), `GifskiEncoder` (JNI), `GifMaker` (the pipeline).
- `save/`: MediaStore publishing, history, the job queue and its foreground service.
- `native/gifski-jni/`: the Rust JNI bridge.

## Notes

- X endpoints need a User-Agent header (an empty one gets 400/401).
- `GifMakerDeviceTest` covers decoding, colour conversion against the platform decoder, gifski output size, total duration and looping.
- In mainland China the phone needs a proxy/VPN: without one, `video.twimg.com` resolves to a poisoned IP and the download times out.
