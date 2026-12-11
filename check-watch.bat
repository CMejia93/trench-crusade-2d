@echo off
rem check-watch.bat - leave this window open while Claude agents work on the repo.
rem An agent asks for a check by writing check-request.txt containing the word  app  or  engine.
rem This script then runs check.bat with that one argument and the agent reads build-check.log.
rem Nothing else is ever run: any other content in the request file is ignored.
rem Close this window to stop it.
setlocal
cd /d "%~dp0"
title Claude check watcher (close to stop)
echo Watching for check-request.txt in %~dp0
echo Allowed requests: app, engine. Close this window to stop.
echo.

:loop
if not exist "check-request.txt" goto :wait
set "REQ="
set /p REQ=<"check-request.txt"
del /q "check-request.txt" >nul 2>&1
if /I "%REQ%"=="app" goto :runapp
if /I "%REQ%"=="engine" goto :runengine
echo [%time%] Ignored an unknown request.
goto :wait

:runapp
echo [%time%] Request: app compile
call "%~dp0check.bat" app nopause
echo [%time%] Finished.
goto :wait

:runengine
echo [%time%] Request: engine tests
call "%~dp0check.bat" engine nopause
echo [%time%] Finished.
goto :wait

:wait
timeout /t 5 /nobreak >nul
goto :loop
