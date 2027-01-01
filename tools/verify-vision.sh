#!/usr/bin/env bash
# Linux test for the exact grid and classifier implementation used in Android.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/checks
g++ -O3 -ffast-math -std=c++17 -fPIC -shared app/src/main/cpp/vision.cpp -o build/checks/vision.so
python3 tests/checkvision.py "${1:-1000}"
