#!/usr/bin/env bash
# JARVIS v6.0 saare tests. Repo root se chalao: bash tests/run_tests.sh
set -e
cd "$(dirname "$0")/.."
mkdir -p /tmp/jarvis-test-classes
echo "== Java unit tests (v5 + v6) =="
javac -encoding UTF-8 -d /tmp/jarvis-test-classes \
  phone/src/com/mexo/jarvis/OfflineRouter.java \
  phone/src/com/mexo/jarvis/V5Engine.java \
  phone/src/com/mexo/jarvis/V6Engine.java \
  phone/src/com/mexo/jarvis/CommandParser.java \
  phone/src/com/mexo/jarvis/DualCharacter.java \
  phone/src/com/mexo/jarvis/Zeno.java \
  phone/src/com/mexo/jarvis/PcMirror.java \
  phone/src/com/mexo/jarvis/LipSync.java \
  phone/src/com/mexo/jarvis/MouthWarp.java \
  phone/src/com/mexo/jarvis/FaceAnim.java \
  phone/src/com/mexo/jarvis/Head3D.java \
  phone/src/com/mexo/jarvis/AppAutomation.java \
  phone/src/com/mexo/jarvis/V89Engine.java \
  phone/src/com/mexo/jarvis/LiveScreen.java \
  phone/src/com/mexo/jarvis/MicSupport.java \
  phone/src/com/mexo/jarvis/VoiceEar.java \
  phone/src/com/mexo/jarvis/ApiBudget.java \
  tests/TestV5.java tests/TestV6.java tests/TestV7.java tests/TestV8.java tests/TestV9.java tests/TestV10.java tests/TestV11.java tests/TestV12.java tests/TestV13.java tests/TestV14.java tests/TestV15.java tests/TestV16.java tests/TestV17.java tests/TestV18.java
java -cp /tmp/jarvis-test-classes TestV5
java -cp /tmp/jarvis-test-classes TestV6
java -cp /tmp/jarvis-test-classes TestV7
java -cp /tmp/jarvis-test-classes TestV8
java -cp /tmp/jarvis-test-classes TestV9
java -cp /tmp/jarvis-test-classes TestV10
java -cp /tmp/jarvis-test-classes TestV11
java -cp /tmp/jarvis-test-classes TestV12
java -cp /tmp/jarvis-test-classes TestV13
java -cp /tmp/jarvis-test-classes TestV14
java -cp /tmp/jarvis-test-classes TestV15
java -cp /tmp/jarvis-test-classes TestV16
java -cp /tmp/jarvis-test-classes TestV17
java -cp /tmp/jarvis-test-classes TestV18
echo "== PC mock tests =="
python3 tests/test_pc_v5.py
python3 tests/test_pc_v6.py
python3 tests/test_pc_v7.py
python3 tests/test_pc_zeno.py
python3 tests/test_pc_lipsync.py
python3 tests/test_pc_jarvis.py
python3 tests/test_pc_3d.py
python3 tests/test_pc_automation.py
python3 tests/test_pc_v88.py
python3 tests/test_pc_v89.py
python3 tests/test_pc_v812.py
if [ -f tests/test_pc_memory.py ]; then python3 tests/test_pc_memory.py; fi
echo "ALL TESTS PASS"
