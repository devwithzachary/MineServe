#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

echo "Running MineServe automated test suite (:core, :designsystem, :desktop, :app)..."
./gradlew :core:test :designsystem:desktopTest :desktop:test :app:testDebugUnitTest --no-daemon

echo "Verifying Google Play Store build variant compilation..."
./gradlew :app:compileDebugKotlin -PplayStoreBuild=true --no-daemon

echo "All automated tests and variant checks passed."
