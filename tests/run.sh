#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if command -v javac >/dev/null 2>&1; then
    javac -Xlint:all -d "$work" src/*.java tests/SimulatorTest.java
else
    java -m jdk.compiler/com.sun.tools.javac.Main -Xlint:all -d "$work" src/*.java tests/SimulatorTest.java
fi
(cd "$work" && java -cp . SimulatorTest)
