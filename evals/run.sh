#!/bin/sh
# Uso: sh evals/run.sh [--save]   (só precisa de JDK 17+; offline, sem chave)
set -e
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$OUT" app/src/main/java/app/openrt/nativeapp/AssistantPolicy.java app/src/test/java/app/openrt/nativeapp/EvalRunner.java
java -Dstdout.encoding=UTF-8 -cp "$OUT" app.openrt.nativeapp.EvalRunner "$@"
