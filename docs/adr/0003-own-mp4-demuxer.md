# Parse Source MP4s ourselves instead of using MediaExtractor

On a vivo phone (Android 15), MediaExtractor and MediaMetadataRetriever find no tracks at all in some valid **Source MP4s**: the newer files from X's "Twitter-vork muxer" (`iso5` brand, 100 Hz timescale, edit list). The vendor build hides its extractor logs, and patching the brand didn't help. So `Mp4Demuxer` reads the boxes itself (moov/stbl, edit list, avcC/hvcC) and feeds Annex-B samples straight to MediaCodec. X serves only small, non-fragmented, single-video-track MP4s, so the parser stays small and runs in JVM unit tests.

## Consequences

Container quirks are now our problem: fragmented MP4 (moof) and codecs other than H.264/HEVC are not supported. Colour info comes from the decoder's output format (the bitstream's VUI), not the container.
