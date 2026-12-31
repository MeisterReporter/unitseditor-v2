#!/usr/bin/env bash
# Starts the editor with UiProbe on a private, invisible display (needs gamescope) and with its own user folder,
# so that neither the screen nor ~/.ue is touched. Drive it with curl, e.g.
#   curl 'localhost:7799/windows'
#   curl 'localhost:7799/shot?file=/tmp/a.png'
# Usage: tools/ui-probe.sh [app arguments, e.g. --open <mod root>]     Stop it with Ctrl+C.
set -euo pipefail
cd "$(dirname "$0")/.."
export PROBE_HOME="${PROBE_HOME:-$PWD/build/uitest/home}" PROBE_PORT="${PROBE_PORT:-7799}"
mkdir -p "$PROBE_HOME/.ue"
sh gradlew -q testClasses writeTestClasspath
export PROBE_CP; PROBE_CP="$(cat build/test-classpath.txt)"
cd "$PROBE_HOME"
exec gamescope --backend headless -W "${PROBE_WIDTH:-1600}" -H "${PROBE_HEIGHT:-900}" -- \
  java -Duser.home="$PROBE_HOME" -Dprobe.port="$PROBE_PORT" ${PROBE_JAVA_OPTS:-} -cp "$PROBE_CP" \
  org.rawedit.unitseditor.uitest.UiProbe "$@"
