#!/usr/bin/env bash
# NEXA Gradle bootstrap: downloads a pinned, SHA-256 verified Gradle distribution.
# This is a lightweight launcher, not the generated Gradle Wrapper JAR script.
set -euo pipefail

GRADLE_VERSION="9.8.2"
GRADLE_SHA256="21bd5da2de49b642904077f38c0efdc7778e92b3ed0889392dca61b97e389607"
GRADLE_USER_HOME_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}"
GRADLE_HOME_DIR="${GRADLE_USER_HOME_DIR}/wrapper/dists/nexa-gradle-${GRADLE_VERSION}"
GRADLE_BIN="${GRADLE_HOME_DIR}/gradle-${GRADLE_VERSION}/bin/gradle"

if [[ ! -x "${GRADLE_BIN}" ]]; then
  mkdir -p "${GRADLE_HOME_DIR}"
  ARCHIVE="${GRADLE_HOME_DIR}/gradle-${GRADLE_VERSION}-bin.zip"
  TEMP_ARCHIVE="${ARCHIVE}.part"
  URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"

  echo "Downloading Gradle ${GRADLE_VERSION}..."
  if command -v curl >/dev/null 2>&1; then
    curl --fail --location --retry 2 --connect-timeout 15 "${URL}" --output "${TEMP_ARCHIVE}"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "${TEMP_ARCHIVE}" "${URL}"
  else
    echo "curl or wget is required." >&2
    exit 127
  fi

  echo "Verifying Gradle distribution SHA-256..."
  if command -v sha256sum >/dev/null 2>&1; then
    printf '%s  %s\n' "${GRADLE_SHA256}" "${TEMP_ARCHIVE}" | sha256sum --check --status
  elif command -v shasum >/dev/null 2>&1; then
    ACTUAL="$(shasum -a 256 "${TEMP_ARCHIVE}" | awk '{print $1}')"
    [[ "${ACTUAL}" == "${GRADLE_SHA256}" ]] || { echo "Gradle checksum mismatch." >&2; exit 1; }
  else
    echo "sha256sum or shasum is required to verify the Gradle distribution." >&2
    exit 127
  fi
  mv "${TEMP_ARCHIVE}" "${ARCHIVE}"
  unzip -q -o "${ARCHIVE}" -d "${GRADLE_HOME_DIR}"
fi

exec "${GRADLE_BIN}" "$@"
