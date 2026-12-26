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
  local version="$1" sources="$2"
  local folder="$releases/com/krizaka/$artifact/$version" classes="$work/classes-$version"
  mkdir -p "$folder" "$classes"
  javac --release 21 -d "$classes" "$sources/com/krizaka/canary/compatibility/Greeting.java"
  jar --create --file "$folder/$artifact-$version.jar" -C "$classes" .
  printf '<project><modelVersion>4.0.0</modelVersion><groupId>com.krizaka</groupId><artifactId>%s</artifactId><version>%s</version></project>\n' \
    "$artifact" "$version" > "$folder/$artifact-$version.pom"
}

# build <folder> [maven option...]: verifies the library with the release profile against the releases of $work/<folder>,
# its log in $work/build.log. The repository takes the folder's name: Maven remembers what a name answered.
build() {
  local folder="$1"
  shift
  "$root/mvnw" -B -ntp -f "$here/pom.xml" clean verify -Prelease -Dgpg.skip -Dmaven.javadoc.skip \
    "-Dcanary.repository=canary-$folder" "-Dcanary.releases=file://$work/$folder" "$@" > "$work/build.log" 2>&1
}

# refused <case> <words the log must have> <folder> [maven option...]
refused() {
  local case="$1" words="$2"
  shift 2
  if build "$@"; then
    echo "::error::$case: the build passed"
    exit 1
  fi
  grep -qF -- "$words" "$work/build.log" || { cat "$work/build.log"; echo "::error::$case: the build failed for another reason"; exit 1; }
  echo "ok - $case"
}

# accepted <case> <folder> [maven option...]
accepted() {
  local case="$1"
  shift
  build "$@" || { cat "$work/build.log"; echo "::error::$case: the build failed"; exit 1; }
  echo "ok - $case"
}

release 0.0.1 "$here/src/released/java"
release "$current" "$here/src/main/java"
printf '<metadata><groupId>com.krizaka</groupId><artifactId>%s</artifactId><versioning><release>%s</release><versions><version>0.0.1</version><version>%s</version></versions></versioning></metadata>\n' \
  "$artifact" "$current" "$current" > "$releases/com/krizaka/$artifact/maven-metadata.xml"

refused "a method removed since an earlier release fails, even when the latest release has the version of the project" \
  "METHOD_REMOVED" releases
mkdir -p "$work/empty"
refused "a jar with no earlier release fails, unless it is named as new" "Could not find previous version" empty
accepted "a class named as a deliberate break may change" releases \
  -Djapicmp.deliberateBreaks=com.krizaka.canary.compatibility.Greeting
refused "a deliberate break frees the class it names, and no other" "METHOD_REMOVED" releases \
  "-Djapicmp.deliberateBreaks=com.krizaka.canary.compatibility.Farewell;com.krizaka.canary.compatibility.Gone"
