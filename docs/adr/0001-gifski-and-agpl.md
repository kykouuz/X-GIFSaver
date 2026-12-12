# Encode GIFs with gifski, and license the project AGPL-3.0

**Full Fidelity** needs the best palette quality available, so we encode **Saved GIFs** with gifski (pngquant quantization, palettes across frames, temporal dithering), called through JNI from a small Rust library. gifski is AGPL-3.0, so the whole app is licensed AGPL-3.0 to match it.

## Considered Options

- **FFmpeg palettegen/paletteuse** (the community-maintained ffmpeg-kit; the original was retired in 2025): LGPL/GPL, but a much larger APK and visibly worse gradients and dithering.
- **A pure Kotlin GIF encoder**: no native code and a permissive license, but the weakest quantization and the slowest encoding.

## Consequences

Moving to a permissive license (MIT/Apache) means replacing the encoder first. Building the app needs a Rust toolchain plus cargo-ndk.
