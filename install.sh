#!/usr/bin/env bash
# Installs the plugin into <Eclipse>/dropins/plugins
# Restart Eclipse afterwards
set -euo pipefail

DIR="$(cd "$(dirname "$0")" && pwd)"
BUNDLE="com.gabriel.eclipse.discordpresence_1.0.0.jar"

if ! ECLIPSE="$("$DIR/find-eclipse.sh")"; then
  printf '%s\n' "Sorry! Could not locate Eclipse" >&2
  printf '%s\n' "Set ECLIPSE_HOME to the directory that contains plugins/, for example:" >&2
  printf '%s\n' "  export ECLIPSE_HOME=/Applications/Eclipse.app/Contents/Eclipse" >&2
  exit 1
fi

if [[ ! -f "$DIR/dist/$BUNDLE" ]]; then
  printf '%s\n' "No prebuilt jar found; building now..."
  "$DIR/build.sh"
fi

if [[ ! -w "$ECLIPSE" ]]; then
  printf '%s\n' "$ECLIPSE is not writable!" >&2
  printf '%s\n' "Use an Eclipse installation you own, or re-run with appropriate permissions." >&2
  exit 1
fi

mkdir -p "$ECLIPSE/dropins/plugins"
cp "$DIR/dist/$BUNDLE" "$ECLIPSE/dropins/plugins/$BUNDLE"

printf '%s\n' "Installed $BUNDLE"
printf '%s\n' "  -> $ECLIPSE/dropins/plugins"
printf '\n'
printf '%s\n' "Quit Eclipse completely and reopen it to load the plugin"
