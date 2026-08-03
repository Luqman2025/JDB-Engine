@echo off
setlocal enabledelayedexpansion

set "MVN_VERSION=3.9.9"
set "ZIP_FILE=%USERPROFILE%\.m2\wrapper\apache-maven-%MVN_VERSION%-bin.zip"
set "CACHE_DIR=%USERPROFILE%\.m2\wrapper\apache-maven-%MVN_VERSION%"

where mvn >nul 2>nul
if %errorlevel%==0 (
  call mvn %*
  exit /b %errorlevel%
)

if not exist "%USERPROFILE%\.m2\wrapper" mkdir "%USERPROFILE%\.m2\wrapper"
if not exist "%CACHE_DIR%" mkdir "%CACHE_DIR%"

if not exist "%ZIP_FILE%" (
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://repo1.maven.org/maven2/org/apache/maven/apache-maven/%MVN_VERSION%/apache-maven-%MVN_VERSION%-bin.zip' -OutFile '%ZIP_FILE%'"
  if errorlevel 1 (
    echo Failed to download Maven %MVN_VERSION%.
    exit /b 1
  )
)

powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -Path '%ZIP_FILE%' -DestinationPath '%CACHE_DIR%' -Force"
if errorlevel 1 (
  echo Failed to extract Maven %MVN_VERSION%.
  exit /b 1
)

for /d %%d in ("%CACHE_DIR%\apache-maven-*") do (
  set "MAVEN_HOME=%%~fd"
)

if not defined MAVEN_HOME (
  echo Unable to locate Maven distribution.
  exit /b 1
)

call "%MAVEN_HOME%\bin\mvn.cmd" %*
