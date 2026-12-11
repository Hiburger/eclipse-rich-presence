#!/usr/bin/env bash
# Builds dist/com.gabriel.eclipse.discordpresence_1.0.0.jar
#
# The compiler is taken from Eclipse's bundled JustJ JRE first, then JAVA_HOME,then javac on PATH.
set -euo pipefail
shopt -s nullglob

DIR="$(cd "$(dirname "$0")" && pwd)"
BUNDLE="com.gabriel.eclipse.discordpresence_1.0.0.jar"

if ! ECLIPSE="$("$DIR/find-eclipse.sh")"; then
  printf '%s\n' "Could not locate Eclipse." >&2
  printf '%s\n' "Set ECLIPSE_HOME to the directory that contains plugins/, for example:" >&2
  printf '%s\n' "  export ECLIPSE_HOME=/Applications/Eclipse.app/Contents/Eclipse" >&2
  exit 1
fi
export ECLIPSE

find_tool() {
  local tool="$1"
  local candidate
  for candidate in \
    "$ECLIPSE"/plugins/org.eclipse.justj.openjdk.hotspot.jre.full.*/jre/bin/"$tool" \
    "$ECLIPSE"/plugins/org.eclipse.justj.openjdk.jre.*/bin/"$tool" \
    "$ECLIPSE"/plugins/org.eclipse.justj.openjdk.jdk.*/bin/"$tool"; do
    if [[ -x "$candidate" ]]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done
  if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/$tool" ]]; then
    printf '%s\n' "$JAVA_HOME/bin/$tool"
    return 0
  fi
  if command -v "$tool" >/dev/null 2>&1; then
    command -v "$tool"
    return 0
  fi
  return 1
}

if ! JAVAC="$(find_tool javac)"; then
  printf '%s\n' "No javac found. Install JDK 21+ or use an Eclipse that bundles one." >&2
  exit 1
fi
if ! JAR="$(find_tool jar)"; then
  printf '%s\n' "No jar tool found next to $JAVAC." >&2
  exit 1
fi

JAVAC_MAJOR="$("$JAVAC" -version 2>&1 | awk '{print $2}' | cut -d. -f1)"
if [[ "$JAVAC_MAJOR" -lt 21 ]]; then
  printf '%s\n' "Java 21 or newer is required, but this compiler is: $("$JAVAC" -version 2>&1)" >&2
  printf '%s\n' "Install JDK 21+ and set JAVA_HOME, or run against a newer Eclipse." >&2
  exit 1
fi

cd "$DIR"
rm -rf build
mkdir -p build/classes dist

find src -name '*.java' -print > build/sources.txt
"$JAVAC" --release 21 -Xlint:all -cp "$ECLIPSE/plugins/*" -d build/classes @build/sources.txt

cp plugin.xml build/classes/

# Assemble into build/ first so a failed build never destroys the jar in dist/,
# and pin the entry timestamps so repeated builds produce an identical file.
JAR_HELP="$("$JAR" --help 2>&1 || true)"
JAR_ARGS=(--create --file "build/$BUNDLE" --manifest META-INF/MANIFEST.MF)
if [[ "$JAR_HELP" == *"--date"* ]]; then
  JAR_ARGS+=(--date=1980-02-01T00:00:00Z)
fi
"$JAR" "${JAR_ARGS[@]}" -C build/classes .

mv -f "build/$BUNDLE" "dist/$BUNDLE"

printf '%s\n' "Built dist/$BUNDLE"
