#!/usr/bin/env bash
# Ejecuta las pruebas de lógica (fechas, estados, recordatorios) en la JVM, sin emulador.
set -euo pipefail
cd "$(dirname "$0")"
KOTLINC="${KOTLINC:-$(command -v kotlinc || echo "$HOME/kotlinc/bin/kotlinc")}"
OUT=app/build/test
rm -rf "$OUT"; mkdir -p "$OUT"
"$KOTLINC" -jvm-target 17 -d "$OUT/tests.jar" app/src/main/kotlin/pe/multiserv/app/Model.kt app/src/test/kotlin/pe/multiserv/app/ModelTest.kt 2>&1 | grep -v '^warning:' || true
KOTLIN_HOME="$(cd "$(dirname "$KOTLINC")/.." && pwd)"
java -cp "$OUT/tests.jar:$KOTLIN_HOME/lib/kotlin-stdlib.jar" pe.multiserv.app.ModelTestKt
