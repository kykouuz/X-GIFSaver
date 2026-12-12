# Save only .gif, even though users ask for "lossless"

X stores every **X GIF** as an H.264 **Source MP4**, and the originally uploaded GIF no longer exists anywhere. We save a real `.gif` at **Full Fidelity** because that is what users can post anywhere. We deliberately do not offer lossless formats (APNG, lossless WebP) or the raw MP4. `.gif` cannot be lossless (256 colours per frame), so the app and README never claim it is.

## Considered Options

- **APNG**: pixels and frame timing are exactly lossless, but many places that accept GIFs don't accept APNG.
- **Raw Source MP4**: truly lossless relative to X, but it isn't a GIF, and general-purpose downloaders already do this.
