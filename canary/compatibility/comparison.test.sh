#!/usr/bin/env bash
# The binary-compatibility check of krizaka-parent, on a real build (krizaka-internal#8323). It needs krizaka-quality and
# krizaka-parent installed from this change, as the CI job `canary` does.
#
#   comparison.test.sh
set -euo pipefail

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
root=$(cd "$here/../.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

artifact=krizaka-canary-compatibility
current=$(sed -n 's:^ *<version>\(.*\)</version>.*:\1:p' "$here/pom.xml" | head -n 1)
releases="$work/releases"

# release <version> <source folder>: puts one release of the library in the test repository.
release() {
  local folder="$releases/com/krizaka/$artifact/$1"
  mkdir -p "$folder" "$work/classes-$1"
  javac --release 21 -d "$work/classes-$1" "$2/com/krizaka/canary/compatibility/Greeting.java"
  jar --create --file "$folder/$artifact-$1.jar" -C "$work/classes-$1" .
  printf '<project><modelVersion>4.0.0</modelVersion><groupId>com.krizaka</groupId><artifactId>%s</artifactId><version>%s</version></project>\n' \
    "$artifact" "$1" > "$folder/$artifact-$1.pom"
}

# build <folder>: verifies the library with the release profile against the releases of $work/<folder>, its log in
# $work/build.log. The repository takes the folder's name: Maven remembers what a name answered.
build() {
  "$root/mvnw" -B -ntp -f "$here/pom.xml" clean verify -Prelease -Dgpg.skip -Dmaven.javadoc.skip \
    "-Dcanary.repository=canary-$1" "-Dcanary.releases=file://$work/$1" > "$work/build.log" 2>&1
}

# refused <case> <words the log must have> <folder>
refused() {
  if build "$3"; then
    echo "::error::$1: the build passed"
    exit 1
  fi
  grep -qF -- "$2" "$work/build.log" || { cat "$work/build.log"; echo "::error::$1: the build failed for another reason"; exit 1; }
  echo "ok - $1"
}

release 0.0.1 "$here/src/released/java"
release "$current" "$here/src/main/java"
printf '<metadata><groupId>com.krizaka</groupId><artifactId>%s</artifactId><versioning><release>%s</release><versions><version>0.0.1</version><version>%s</version></versions></versioning></metadata>\n' \
  "$artifact" "$current" "$current" > "$releases/com/krizaka/$artifact/maven-metadata.xml"

refused "a method removed since an earlier release fails, even when the latest release has the version of the project" \
  "METHOD_REMOVED" releases
mkdir -p "$work/empty"
refused "a jar with no earlier release fails, unless it is named as new" "Could not find previous version" empty
