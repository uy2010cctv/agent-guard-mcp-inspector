#!/bin/sh
# Source-only launcher: CI supplies the pinned Gradle through setup-gradle.
# Generate the official binary wrapper on a JDK host with the command in README.md.
set -eu
cd "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
if ! command -v gradle >/dev/null 2>&1; then
  echo 'Gradle is unavailable. Use GitHub Actions, or install JDK 21 and Gradle 8.10.2.' >&2
  exit 1
fi
exec gradle "$@"
