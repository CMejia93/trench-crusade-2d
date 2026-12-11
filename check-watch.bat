@echo off
rem check-watch.bat - leave this window open while Claude agents work on the repo.
rem An agent asks for work by writing check-request.txt containing one word:
rem   app     -> check.bat app     (app compile; result in build-check.log)
rem   engine  -> check.bat engine  (engine quick suite; result in build-check.log)
rem   bundle  -> git bundle create repo.bundle --all  (result in git-check.log)
rem   pull    -> git pull --ff-only agent.bundle main (result in git-check.log)
rem Nothing else is ever run: any other content in the request file is ignored.
rem "pull" only fast-forwards: if your branch and the agent's have diverged it changes nothing.
rem Close this window to stop it.
setlocal
cd /d "%~dp0"
title Claude check watcher (close to stop)
echo Watching for check-request.txt in %~dp0
echo Allowed requests: app, engine, bundle, pull. Close this window to stop.
echo.

:loop
if not exist "check-request.txt" goto :wait
set "REQ="
set /p REQ=<"check-request.txt"
del /q "check-request.txt" >nul 2>&1
if /I "%REQ%"=="app" goto :runapp
if /I "%REQ%"=="engine" goto :runengine
if /I "%REQ%"=="bundle" goto :runbundle
if /I "%REQ%"=="pull" goto :runpull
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

:runbundle
echo [%time%] Request: repo bundle
set "GLOG=%~dp0git-check.log"
echo Request: bundle > "%GLOG%"
echo Uncommitted changes below are NOT in the bundle: >> "%GLOG%"
git status --short >> "%GLOG%" 2>&1
echo ---- >> "%GLOG%"
git bundle create repo.bundle --all >> "%GLOG%" 2>&1
if errorlevel 1 (echo RESULT: FAIL - bundle >> "%GLOG%") else (echo RESULT: PASS - bundle >> "%GLOG%")
echo [%time%] Finished.
goto :wait

:runpull
echo [%time%] Request: pull agent.bundle
set "GLOG=%~dp0git-check.log"
echo Request: pull > "%GLOG%"
if not exist "agent.bundle" (
  echo RESULT: FAIL - pull - agent.bundle not found >> "%GLOG%"
  goto :wait
)
git pull --ff-only agent.bundle main >> "%GLOG%" 2>&1
if errorlevel 1 (echo RESULT: FAIL - pull >> "%GLOG%") else (echo RESULT: PASS - pull >> "%GLOG%")
git log --oneline -3 >> "%GLOG%" 2>&1
echo [%time%] Finished.
goto :wait

:wait
timeout /t 5 /nobreak >nul
goto :loop
