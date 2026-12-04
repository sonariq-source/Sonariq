# Contributing to Sonariq

*Thank you for contributing to Sonariq. These guidelines keep the development and review process smooth.*

## Contents

- [Proposing contributions](#proposing-contributions)
- [Branch and pull request workflow](#branch-and-pull-request-workflow)
- [Development setup](#development-setup)
- [Build and test commands](#build-and-test-commands)
- [Code quality](#code-quality)
- [Audio changes and telemetry](#audio-changes-and-telemetry)
- [Review process](#review-process)
- [Dependencies and licensing](#dependencies-and-licensing)

## Proposing contributions

- Substantial features, refactors, or UI redesigns should normally be discussed before implementation. Open an issue on GitHub to outline your proposal.
- Straightforward bug fixes, documentation improvements, or minor corrections can be submitted directly as a Pull Request.

## Branch and pull request workflow

Always check the repository for the current active version or development branch before starting work.

New work should normally be based on the latest active version or development branch rather than `main`, unless maintainers explicitly instruct otherwise. As new release cycles begin, the target branch advances accordingly.

When contributing:

- Fork the repository and create a descriptive branch (for example, `fix/streaming-buffer`, `docs/translation-guide`).
- Keep pull requests focused on a single change or bug fix. Avoid mixing unrelated refactors, cosmetic tweaks, or mass reformatting with functional changes.
- Keep your branch reasonably synchronized with the target base branch.
- Provide a clear PR description explaining what was changed and why.
- Include relevant testing and validation details with your PR.
- Address review feedback promptly and keep discussions focused on technical merits.

## Development setup

The project requires the following tools:

| Tool | Requirement |
|---|---|
| **JDK** | Java Development Kit 17 (Eclipse Temurin 17 recommended). |
| **Android SDK** | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`. |
| **C/C++ NDK & CMake** | CMake 3.22.1+ and Android NDK (for the native audio DSP components under `app/src/main/cpp`). |
| **Listen Together backend (optional)** | Go 1.22+ if developing or testing the party server (`backend/`). |

## Build and test commands

Run Gradle commands from the repository root.

Build:

```bash
./gradlew assembleDevDebug
```

Windows:

```powershell
.\gradlew.bat assembleDevDebug
```

Tests:

```bash
./gradlew testDevDebugUnitTest
```

Windows:

```powershell
.\gradlew.bat testDevDebugUnitTest
```

Run a specific test:

```bash
./gradlew testDevDebugUnitTest --tests "com.music.sonariq.playback.audio.DirectAudioStreamingRegressionTest"
```

## Code quality

- Follow idiomatic Kotlin and Jetpack Compose conventions.
- Maintain the project's existing architecture and separation of concerns (UI, domain logic, playback services, and data repositories).
- Write unit tests for new logic, fixes, and edge cases.
- Run relevant tests, do not introduce new failures, and document known pre-existing failures when applicable.
- Keep diffs focused and minimal. Avoid unnecessary third-party dependencies.

## Audio changes and telemetry

For audio changes: application telemetry must not be presented as proof of physical hardware behavior unless that hardware behavior was actually verified.

Distinguish clearly between source metadata, decoder format, internal DSP format, AudioTrack output, AudioFlinger/HAL state, advertised device capability, and external physical endpoint behavior.

## Review process

All pull requests require review and approval by repository maintainers before merging. Maintainers review changes for correctness, architecture fit, and maintainability.

## Dependencies and licensing

Sonariq is licensed under the **GNU General Public License v3.0 (GPLv3)**.

All contributed code and dependencies must be strictly compatible with GPLv3. Avoid introducing external dependencies unless strictly necessary; any new dependency must be evaluated for necessity, binary size, and license compliance.
