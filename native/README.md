# gifski JNI library

`gifski-jni` is a small Rust library that exposes gifski to `GifskiEncoder.kt`. The APK needs it to save GIFs.

## One-time setup

```powershell
winget install Rustlang.Rustup
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk
```

You also need the Android NDK. The script uses `ANDROID_NDK_HOME`, or the newest NDK under the SDK's `ndk/` folder.

## Build

```powershell
./native/build.ps1
```

This writes `libgifski_jni.so` to `app/src/main/jniLibs/<abi>/`. Gradle packages it automatically.
