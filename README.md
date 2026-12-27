# VoiceBalance

**Per-player voice volume control and automatic voice leveling for Simple Voice Chat.**

VoiceBalance is a client-side Fabric mod. It provides individual player volume control using a configurable keyboard modifier and mouse wheel (default: Left Alt), per-speaker automatic voice leveling, and an on-player volume indicator.

## Supported Minecraft versions

This repository contains two independent Gradle projects:

- `minecraft-26.3` — Minecraft 26.3 / Fabric / Java 25
- `minecraft-26.4` — Minecraft 26.4 / Fabric / Java 25

Build each version separately from its folder using `BUILD.bat` on Windows, or run `gradle clean build` from that folder with JDK 25 installed. The resulting JAR is placed in that version's `build/libs/` directory.

## Dependencies

Install the matching versions of Fabric Loader, Fabric API, Simple Voice Chat, and YetAnotherConfigLib (YACL) for the Minecraft version you use. Mod Menu is optional.

## Important source and licensing note

The current build projects include `libs/voicewheel-base-0.0.5.jar`. That archive contains compiled `VoiceWheelCore` classes without their corresponding Java source files. Its embedded `LICENSE_SimpleVoiceChatScroll` states CC0 1.0, but this repository does not yet include the missing source code. The MIT license at the repository root applies only to original VoiceBalance source and project files authored for this repository; it does not relicense bundled dependencies or third-party assets.

Before presenting this repository as a fully source-complete release, replace the compiled base JAR with its corresponding source files (or otherwise document its provenance and keep its separate license notice). Do not remove the embedded CC0 notice from the JAR.

## License

Original VoiceBalance project code: MIT License. See [`LICENSE`](LICENSE).

The bundled `voicewheel-base-0.0.5.jar` contains a separate CC0 1.0 notice. Other libraries are resolved by Gradle and remain under their respective licenses.

## Project identity

The Fabric mod id and Java package remain `voicewheel` / `ru.don4ara.voicewheel` for compatibility with existing configurations. The user-facing project and output JAR name are VoiceBalance.
