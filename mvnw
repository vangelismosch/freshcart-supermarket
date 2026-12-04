#!/bin/sh
# ----------------------------------------------------------------------------
# Maven Wrapper (script-only)
#
# Downloads the Maven version named in .mvn/wrapper/maven-wrapper.properties
# into ~/.m2/wrapper/dists the first time it runs, then runs that Maven.
# This means nobody on the team needs Maven installed, and everyone builds
# with the same Maven version.
#
# Environment variables:
#   JAVA_HOME        - JDK to use (otherwise `java` on PATH)
#   MAVEN_USER_HOME  - where Maven is downloaded (default: ~/.m2)
#   MVNW_VERBOSE     - set to "true" to print what the wrapper is doing
# ----------------------------------------------------------------------------
set -eu

log() { [ "${MVNW_VERBOSE:-false}" != true ] || printf '%s\n' "$*"; }
die() { printf 'mvnw: %s\n' "$*" >&2; exit 1; }

# Find the project base directory (the folder containing .mvn)
BASE_DIR=$(cd "$(dirname "$0")" && pwd)
PROPS="$BASE_DIR/.mvn/wrapper/maven-wrapper.properties"
[ -f "$PROPS" ] || die "cannot find $PROPS"

# Read distributionUrl from the properties file
DIST_URL=$(sed -n 's/^[[:space:]]*distributionUrl[[:space:]]*=[[:space:]]*//p' "$PROPS" | tr -d '\r' | head -n 1)
[ -n "$DIST_URL" ] || die "distributionUrl is missing in $PROPS"

# e.g. apache-maven-3.9.11-bin.zip -> apache-maven-3.9.11
DIST_FILE=${DIST_URL##*/}
DIST_NAME=${DIST_FILE%.zip}
DIST_NAME=${DIST_NAME%-bin}

# A short hash of the URL keeps different download sources apart
if command -v shasum >/dev/null 2>&1; then
  URL_HASH=$(printf '%s' "$DIST_URL" | shasum -a 256 | cut -c1-16)
elif command -v sha256sum >/dev/null 2>&1; then
  URL_HASH=$(printf '%s' "$DIST_URL" | sha256sum | cut -c1-16)
else
  URL_HASH=default
fi

MAVEN_HOME="${MAVEN_USER_HOME:-$HOME/.m2}/wrapper/dists/$DIST_NAME/$URL_HASH"

if [ ! -x "$MAVEN_HOME/bin/mvn" ]; then
  log "Downloading $DIST_URL"
  command -v unzip >/dev/null 2>&1 || die "'unzip' is required to install Maven"
  mkdir -p "$MAVEN_HOME"
  TMP_DIR=$(mktemp -d "${TMPDIR:-/tmp}/mvnw.XXXXXX")
  trap 'rm -rf "$TMP_DIR"' EXIT INT TERM

  if command -v curl >/dev/null 2>&1; then
    curl -fsSL -o "$TMP_DIR/$DIST_FILE" "$DIST_URL" || die "download failed: $DIST_URL"
  elif command -v wget >/dev/null 2>&1; then
    wget -q -O "$TMP_DIR/$DIST_FILE" "$DIST_URL" || die "download failed: $DIST_URL"
  else
    die "neither curl nor wget is available to download Maven"
  fi

  unzip -q "$TMP_DIR/$DIST_FILE" -d "$TMP_DIR/unpacked" || die "could not unzip $DIST_FILE"
  # The zip contains a single top-level folder, e.g. apache-maven-3.9.11/
  SRC_DIR=$(find "$TMP_DIR/unpacked" -mindepth 1 -maxdepth 1 -type d | head -n 1)
  [ -x "$SRC_DIR/bin/mvn" ] || die "downloaded archive does not look like a Maven distribution"
  rm -rf "$MAVEN_HOME"
  mv "$SRC_DIR" "$MAVEN_HOME"
  rm -rf "$TMP_DIR"
  trap - EXIT INT TERM
  log "Installed Maven to $MAVEN_HOME"
fi

# Make sure Maven runs against this project, wherever mvnw was called from
export MAVEN_PROJECTBASEDIR="${MAVEN_BASEDIR:-$BASE_DIR}"
exec "$MAVEN_HOME/bin/mvn" "$@"
