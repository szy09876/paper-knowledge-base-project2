@echo off
setlocal
cd /d "%~dp0"
call mvn -q package
if errorlevel 1 (
  echo Build failed. Check that JDK 17 or later and Maven are installed.
  pause
  exit /b 1
)
java -jar target\paper-knowledge-base-2.0.0.jar
if errorlevel 1 pause
