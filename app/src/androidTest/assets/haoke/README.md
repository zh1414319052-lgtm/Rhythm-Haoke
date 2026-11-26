These are synthetic test tones, created for the QA tests with FFmpeg's sine source.
They contain no user music or account data. The generated waveforms are dedicated
to the public domain under CC0-1.0. They are Android test assets, not application assets.

Recreate with FFmpeg:

    ffmpeg -f lavfi -i sine=frequency=440:duration=18 -filter:a volume=0.08 -metadata title="QA Calm FLAC" -metadata artist="Haoke Synthetic" -metadata album="QA Test Library" -c:a flac calm.flac
    ffmpeg -f lavfi -i sine=frequency=523:duration=18 -filter:a volume=0.08 -metadata title="QA Light MP3" -metadata artist="Haoke Synthetic" -metadata album="QA Test Library" -c:a libmp3lame light.mp3
