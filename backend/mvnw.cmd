@echo off
setlocal enabledelayedexpansion
rem ---------------------------------------------------------------------------
rem CogOnline Maven wrapper. Bootstraps a local Apache Maven install under
rem .mvn/ on first use, then delegates every argument to it.
rem ---------------------------------------------------------------------------
set "MAVEN_VERSION=3.9.9"
set "BASE_DIR=%~dp0"
set "MVN_HOME=%BASE_DIR%.mvn\apache-maven-%MAVEN_VERSION%"
set "MVN_BIN=%MVN_HOME%\bin\mvn.cmd"

if not exist "%MVN_BIN%" (
  echo [mvnw] Apache Maven %MAVEN_VERSION% not found. Downloading once...
  if not exist "%BASE_DIR%.mvn" mkdir "%BASE_DIR%.mvn"
  powershell -NoProfile -ExecutionPolicy Bypass -Command ^
    "$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue';" ^
    "$url='https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/%MAVEN_VERSION%/apache-maven-%MAVEN_VERSION%-bin.zip';" ^
    "$zip=Join-Path $env:TEMP 'apache-maven-%MAVEN_VERSION%-bin.zip';" ^
    "Invoke-WebRequest -Uri $url -OutFile $zip;" ^
    "Expand-Archive -Path $zip -DestinationPath '%BASE_DIR%.mvn' -Force"
  if errorlevel 1 (
    echo [mvnw] Failed to download Apache Maven. Check your internet connection.
    exit /b 1
  )
)

call "%MVN_BIN%" %*
set "MVN_EXIT=%ERRORLEVEL%"
endlocal & exit /b %MVN_EXIT%
