#!/usr/bin/env bash
# Prints the Eclipse installation directory (plugins/)
#
# Override the search by setting ECLIPSE_HOME, for example: export ECLIPSE_HOME=/Applications/Eclipse.app/Contents/Eclipse
# Exits non-zero when no Eclipse installation can be found
set -euo pipefail
shopt -s nullglob

if [[ -n "${ECLIPSE_HOME:-}" ]]; then
  printf '%s\n' "${ECLIPSE_HOME%/}"
  exit 0
fi

for candidate in \
  /Applications/Eclipse.app/Contents/Eclipse \
  "$HOME/Applications/Eclipse.app/Contents/Eclipse" \
  /opt/homebrew/Caskroom/eclipse-ide/*/Eclipse.app/Contents/Eclipse \
  "/Applications/Eclipse IDE.app/Contents/Eclipse" \
  "$HOME/eclipse" \
  "$HOME/eclipse-ide" \
  /opt/eclipse \
  /usr/lib/eclipse \
  /usr/share/eclipse \
  /snap/eclipse/current; do
  if [[ -d "$candidate/plugins" ]]; then
    printf '%s\n' "${candidate%/}"
    exit 0
  fi
done

exit 1
