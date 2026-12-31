#!/usr/bin/env bash
# Measures the Copilot with a local Ollama model on typical requests. Nothing is written into the mod except its .ue folder.
# Usage: tools/assistant-eval.sh <mod root> <model> [<number of a task>...]
set -euo pipefail
cd "$(dirname "$0")/.."
export PROBE_HOME="${PROBE_HOME:-$PWD/build/uitest/home}"
[ -n "${SKIP_BUILD:-}" ] || sh gradlew -q testClasses writeTestClasspath
exec gamescope --backend headless -- java -Duser.home="$PROBE_HOME" ${EVAL_JAVA_OPTS:-} \
  -cp "$(cat build/test-classpath.txt)" org.rawedit.ai.eval.AssistantEval "$@" 2>/dev/null
