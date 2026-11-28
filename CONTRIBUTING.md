# Contributing to MineServe

Thank you for contributing to MineServe. All code in this repository is licensed under GPL-3.0.

## Project Structure

- `:core`: Platform-agnostic Kotlin models, API clients, file/archive utilities, proxy config writers, task scheduling, and HTTP helpers.
- `:designsystem`: Shared Compose Multiplatform Material Design 3 theme, color tokens, and reusable UI components.
- `:app`: Android application (Jetpack Compose UI, PRoot/PTY server engine, foreground service, and embedded Web Remote Admin).
- `:desktop`: Desktop and headless JVM application (Compose Multiplatform UI, native `ProcessBuilder` engine, CLI, and embedded Web Remote Admin).
- `core/src/main/resources/webadmin/`: Shared static Web Remote Admin frontend served by both Android and Desktop.

## Running Builds and Tests

Run the unit test suites across all modules:

```bash
./gradlew :core:test :desktop:test :app:testDebugUnitTest
```

Run the Desktop GUI or install the Android debug build on a connected device:

```bash
./gradlew :desktop:run
./gradlew installDebug
```

## Pull Request Guidelines

- Keep each pull request focused on a single bug fix or feature so diffs stay easy to review.
- Put shared business logic, parsers, and network/file helpers in `:core` instead of duplicating code between `:app` and `:desktop`.
- Keep `:app` 100% open-source and F-Droid compliant. Do not add proprietary Google Play Services or Play Billing SDKs.
- Test your changes locally (`:core:test`, `:desktop:test`, `:app:testDebugUnitTest`) before opening a pull request.
- If you use AI coding assistants, follow the review and accountability rules in [AI.md](AI.md).
