#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
target=app/src/main/cpp/whisper.cpp
if [ ! -f "$target/CMakeLists.txt" ]; then
    git clone --depth 1 --branch v1.7.6 https://github.com/ggml-org/whisper.cpp.git "$target"
fi
