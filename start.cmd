@echo off
rem Dubbelklicka f”r att starta Jobtracker
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start.ps1"
if errorlevel 1 (
  echo.
  echo N†got gick fel - se meddelandet ovanf”r.
  pause
)
