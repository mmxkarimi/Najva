<h1 align="center">Najva · نجوا</h1>

<p align="center">
  An open-source, 100% offline, and private Speech-to-Text voice keyboard for Android.<br>
  Designed for effortless Persian and English voice typing — completely on-device.
</p>

<p align="center">
  <a href="https://github.com/mmxkarimi/Najva/actions/workflows/release.yaml"><img alt="Build and release Android APK" src="https://github.com/mmxkarimi/Najva/actions/workflows/release.yaml/badge.svg"></a>
  <img alt="Platform" src="https://img.shields.io/badge/Android-10%2B%20(API%2029%2B)-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Rust" src="https://img.shields.io/badge/Rust-tinyasr-000000?logo=rust&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white">
  <img alt="Material 3" src="https://img.shields.io/badge/Material%203-6750A4">
  <a href="LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg"></a>
</p>

---

## About

**Najva** (*نجوا*, meaning *whisper* in Persian) is a calm, clutter-free Android voice input keyboard (`InputMethodService`). Everything runs locally on your phone with **zero internet access**, **zero cloud servers**, and **zero Google Mobile Services (GMS)** dependencies.

## Features

- **100% Offline & Private** — Requests no `INTERNET` permission, collects no telemetry, and ships without GMS, Firebase, or proprietary SDKs.
- **On-Device Speech Recognition** — Powered by [`tinyasr`](https://github.com/dkaraush/tinyasr) (quantized INT4 Zipformer2 streaming + full-context re-decoding), `tinylid` spoken language identification, and [Silero VAD](https://github.com/snakers4/silero-vad), compiled into a zero-dependency native Rust library (`libtinyasr.so`).
- **3-Mode In-Keyboard Language Switcher (`Auto | EN | فا`)**:
  - **Auto** — Automatically detects spoken Persian or English using `tinylid` + Silero VAD and streams straight into the matching recognizer.
  - **EN** — Dictates directly in English (`en-fa.tzf`).
  - **فا** — Dictates directly in Persian using the dedicated Persian model (`fa.tzf`).
- **Smooth IME Experience** — Live composing text, smart spacing, reactive voice waveform, continuous hold-to-repeat Backspace, Done/Enter key, subtle haptics toggle, and automatic switching back to your previous keyboard when dismissed.
- **Material 3 UI** — Supports Dynamic Color (Material You), Light & Dark themes, English & Persian localization with full RTL support, and an in-app Open Source Licenses screen.
- **Multi-ABI Native Performance** — Prebuilt for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64` with automatic big-core CPU affinity pinning.

## Bundled On-Device Models

All model weights are bundled directly inside the APK under `app/src/main/assets/models/` and extracted once to `noBackupFilesDir/models/` on first use:

| File | Role |
| --- | --- |
| `fa.tzf.gz` | Dedicated Persian (`fa`) Zipformer2 INT4 ASR model |
| `en-fa.tzf.gz` | Bilingual English + Persian Zipformer2 INT4 ASR model (used for `en`) |
| `tinylid.bin.gz` | Spoken language identification model (`en` vs. `fa`) |
| `silero_vad.onnx` | Silero Voice Activity Detection for speech segmentation and pause detection |

## Installation & Setup

1. Download the latest APK for your device architecture (most modern phones use `arm64-v8a`, or choose `universal`) from [GitHub Releases](https://github.com/mmxkarimi/Najva/releases).
2. Install and open **Najva**.
3. Tap **Open keyboard settings** and enable **Najva Voice**.
4. Tap **Allow microphone** to grant on-device audio capture permission.
5. In any text field, tap the keyboard switcher (globe/keyboard icon) to switch to **Najva Voice**, tap the microphone, and speak.

## Permissions

| Permission | Purpose |
| --- | --- |
| `android.permission.RECORD_AUDIO` | Captures 16 kHz mono audio locally for offline speech-to-text transcription. |

No network, storage, contacts, or location permissions are requested.

## Architecture

```text
Najva/
├── app/                         # Android app & IME (Kotlin, Jetpack Compose, Material 3)
│   └── src/main/
│       ├── assets/models/       # Bundled offline ASR, LID, and VAD weights
│       └── java/ir/mmxkarimi/najva/
│           ├── asr/             # TinyAsrNative (JNI), ModelStorage, AudioCaptureController, NajvaSpeechEngine
│           ├── ime/             # NajvaInputMethodService, VoiceKeyboardTray
│           ├── data/            # DataStore preferences & IME setup helper
│           └── ui/              # Settings, About, Open Source Licenses screens & theme
├── tinyasr/                     # Zero-dependency Rust speech engine + Android JNI bridge (src/jni.rs)
└── buildSrc/                    # BuildTinyAsrNativeLibsTask (Cargo + NDK cross-compilation for 4 ABIs)
```

## Building from Source

### Prerequisites

- **JDK 17** or newer
- **Android SDK** (`compileSdk` 37, `minSdk` 29) and **Android NDK** (e.g. `28.2.13676358`)
- **Rust** (`>= 1.85`, edition 2024) with Android compilation targets installed:

```bash
rustup target add \
  aarch64-linux-android \
  armv7-linux-androideabi \
  i686-linux-android \
  x86_64-linux-android
```

### Build Commands

Gradle automatically cross-compiles `tinyasr` into `libtinyasr.so` and packages it into the APK:

```bash
# Build debug APKs (all 4 ABIs + universal)
./gradlew assembleDebug

# Faster local build for a single ABI (e.g. modern ARM64 phones)
./gradlew assembleDebug -Ptinyasr.abis=arm64-v8a

# Build release APKs (requires release signing keystore properties/env)
./gradlew assembleRelease
```

Optional Gradle properties for native builds:
- `-Ptinyasr.abis=arm64-v8a` — Comma-separated list of ABIs to compile (`armeabi-v7a,arm64-v8a,x86,x86_64` by default).
- `-Ptinyasr.profile=debug|release` — Cargo profile (`release` by default).
- `-Ptinyasr.ndkDir=/path/to/ndk` — Override NDK path (also reads `ANDROID_NDK_HOME` or `local.properties`).

## Acknowledgements

- **Telegram developers & [tinyasr](https://github.com/dkaraush/tinyasr)** — A big thank you to the Telegram developers for building and open-sourcing `tinyasr`, the lightweight, zero-dependency on-device speech recognition and `tinylid` engine powering Najva (GPL-3.0-or-later).
- **[Silero VAD](https://github.com/snakers4/silero-vad)** — Pre-trained voice activity detector (MIT).
- **[AboutLibraries](https://github.com/mikepenz/AboutLibraries)** — Open-source dependency license viewer (Apache-2.0).

## License

This project is licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for details.
