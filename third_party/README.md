# Corresponding dependency sources

`source-lock.json` pins the native libraries bundled by the upstream application and their complete source revisions, plus jaudiotagger and the new Ed25519 verifier. Source archives are supplied in this edition's GitHub source Release. They can also be fetched independently with verified HTTPS:

```powershell
python scripts/haoke/fetch-source-inputs.py --output <source-input-directory>
```

Each archive is checked against the recorded SHA-256. Extract a tar archive with its single enclosing directory removed at `restoreTo`; these destinations are relative to a separate dependency-build directory. Restore submodules at their recorded commits, rather than a moving branch. Keep each archive's license/notice files.

* Jellyfin `media3-ffmpeg-decoder:1.9.0+1`: wrapper commit `af9ee4e26b2045e3ea6f2ebf4a18ac8ebfeae396`; Media3 and FFmpeg gitlink commits are recorded separately. The wrapper's `build.sh`, Gradle files and workflows provide the original build recipe, decoder list and NDK `26.1.10909125` / Linux build host requirements. Run that recipe in the restored wrapper tree. The app consumes the unmodified Maven AAR; this release does not claim to have recompiled those native binaries.
* Android TagLib `1.0.6-haoke.1`: the original wrapper release points to an unavailable native gitlink. Haoke rebuilds JNI from the public official TagLib `v2.2.1` commit and its pinned utfcpp submodule. Wrapper Kotlin bytecode/API is retained. `scripts/haoke/rebuild-taglib.py` applies only the documented CMake minimum-version compatibility change and rebuilds all four ABIs with the original NDK version; `taglib-build.json` records source, output and recipe hashes. `taglib-haoke-1.0.6.aar` is the checked build input used by Haoke. Obtain the original wrapper AAR from its declared Maven coordinate and pass it as `--upstream-aar`.
* jaudiotagger `3.0.1`: the published Java source JAR includes its implementation. Preserve its LGPL notices.
* Bouncy Castle `1.87`: the published source JAR corresponds to the lightweight Ed25519 classes used by this edition. Its full license is also included in the APK assets.

Standard managed libraries and build tools are versioned in the Gradle catalog and wrapper. Their published Maven source artifacts remain obtainable from the repositories named in `settings.gradle.kts`. Android SDK/JDK/NDK are external toolchains. No APK signing identity or website credential forms part of the source bundle.

The Media3 and TagLib archives omit test audio/video assets (and Media3 demo modules). Required implementation/build/license files remain. The lock records original download hashes and the deterministic source-only archive hashes; `fetch-source-inputs.py` performs the same filtering. No third-party commercial music test fixtures are redistributed.
