#!/usr/bin/env bash
# Removes the plugin from <Eclipse>/dropins/plugins
# You'll have to restart Eclipse afterwards.
set -euo pipefail

DIR="$(cd "$(dirname "$0")" && pwd)"
BUNDLE="com.gabriel.eclipse.discordpresence_1.0.0.jar"

if ! ECLIPSE="$("$DIR/find-eclipse.sh")"; then
  printf '%s\n' "Sorry, could not locate Eclipse..." >&2
  printf '%s\n' "Set ECLIPSE_HOME to the directory that contains plugins/." >&2
  exit 1
fi

TARGET="$ECLIPSE/dropins/plugins/$BUNDLE"

if [[ -f "$TARGET" ]]; then
  rm "$TARGET"
  printf '%s\n' "Removed $TARGET"
else
  printf '%s\n' "Not installed: $TARGET"
fi

printf '%s\n' "Unistalled! Quit Eclipse completely and reopen it for the change to take effect."
