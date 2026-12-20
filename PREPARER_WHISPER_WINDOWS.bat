@echo off
cd /d "%~dp0"
if not exist "app\src\main\cpp\whisper.cpp\CMakeLists.txt" git clone --depth 1 --branch v1.7.6 https://github.com/ggml-org/whisper.cpp.git app/src/main/cpp/whisper.cpp
if errorlevel 1 exit /b 1
