@rem Minimal Gradle startup script for Windows
@echo off
set DIRNAME=%~dp0
set APP_HOME=%DIRNAME%
set GRADLE_VERSION=9.2.1
set DIST_DIR=%USERPROFILE%\.gradle\wrapper\dists\gradle-%GRADLE_VERSION%-bin
set GRADLE_BIN=%DIST_DIR%\gradle-%GRADLE_VERSION%\bin\gradle.bat

if not exist "%GRADLE_BIN%" (
  echo Please download https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip and unzip it to %DIST_DIR%.
  exit /b 1
)

"%GRADLE_BIN%" %*
