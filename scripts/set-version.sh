#!/bin/sh
# Sets the release version across the Maven and OSGi metadata. Called by
# semantic-release's prepare step. Tycho requires pom versions to end in
# -SNAPSHOT when bundle and feature versions end in .qualifier, so both keep
# their suffix; the built qualifier is the build timestamp.
set -eu

NEW_VERSION=${1:?usage: set-version.sh <major.minor.patch>}
case "$NEW_VERSION" in
  *[!0-9.]* | "") echo "invalid version: $NEW_VERSION" >&2; exit 1 ;;
esac

cd "$(dirname "$0")/.."
OLD_VERSION=$(sed -n 's|^  <version>\(.*\)-SNAPSHOT</version>$|\1|p' pom.xml | head -n 1)
if [ -z "$OLD_VERSION" ]; then
  echo "could not read the current version from pom.xml" >&2
  exit 1
fi

for file in pom.xml */*/pom.xml; do
  OLD="$OLD_VERSION-SNAPSHOT" NEW="$NEW_VERSION-SNAPSHOT" perl -pi -e 's/\Q$ENV{OLD}\E/$ENV{NEW}/g' "$file"
done
for file in */*/META-INF/MANIFEST.MF features/*/feature.xml; do
  OLD="$OLD_VERSION.qualifier" NEW="$NEW_VERSION.qualifier" perl -pi -e 's/\Q$ENV{OLD}\E/$ENV{NEW}/g' "$file"
done
