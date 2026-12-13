#!/usr/bin/env bash
# JARVIS v5.0 saare tests. Repo root se chalao: bash tests/run_tests.sh
set -e
cd "$(dirname "$0")/.."
mkdir -p /tmp/jarvis-test-classes
echo "== Java unit tests =="
javac -encoding UTF-8 -d /tmp/jarvis-test-classes \
  phone/src/com/mexo/jarvis/OfflineRouter.java \
  phone/src/com/mexo/jarvis/V5Engine.java \
  tests/TestV5.java
java -cp /tmp/jarvis-test-classes TestV5
echo "== PC mock tests =="
python3 tests/test_pc_v5.py
echo "ALL TESTS PASS"
