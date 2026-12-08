@echo off
rem Builds and starts the whole Elevate system: central control,
rem the elevators, the user interface and, with -Evaluation, the
rem evaluation system. See docs/run-system.md.
rem Example: start-system.bat -Floors 20 -Elevators 4
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\start-system.ps1" %*
rem Keep the window open after an error, so that it can be read
rem when the script was started with a double click.
if errorlevel 1 pause
