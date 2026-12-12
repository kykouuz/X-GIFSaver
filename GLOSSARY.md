# X-GIFsaver

A mobile app that saves GIF posts from public X posts back as real .gif files, as faithfully as the GIF format allows.

## Language

**Post**:
A single public X status, identified by its numeric ID, that the user hands to the app.
_Avoid_: Tweet, status, link

**Quoted GIF**:
An **X GIF** that belongs to a post quoted by the **Post**, not to the **Post** itself.
_Avoid_: Embedded GIF, nested GIF

**X GIF**:
A media item that X labels as a GIF in a post. X stores it as a **Source MP4**, not as a GIF file.
_Avoid_: Twitter GIF, animated_gif, GIF post

**Source MP4**:
The single silent, looping MP4 that X serves for an **X GIF**. It is the most faithful copy that exists anywhere; the originally uploaded GIF is gone.
_Avoid_: Original GIF, video, variant

**Source Frame**:
One decoded picture of a **Source MP4**, together with its display duration.
_Avoid_: Image, still

**Saved GIF**:
The .gif file the app writes to the user's device for one **X GIF**, rebuilt from its **Source Frames**.
_Avoid_: Output, download, export, converted file

**Full Fidelity**:
The quality standard for every **Saved GIF**: the same resolution as the **Source Frames**, the same total duration, and color loss limited to the unavoidable 256-color GIF limit. Frames are kept one-for-one up to 50 fps; above 50 fps, neighbouring frames are merged. Nothing is scaled down and no file-size cap applies.
_Avoid_: Lossless, original quality, HD
