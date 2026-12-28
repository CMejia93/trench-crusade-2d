@echo off
rem check-watch.bat - leave this window open while Claude agents work on the repo.
rem An agent asks for work by writing check-request.txt containing one word:
rem   app     -> check.bat app     (app compile; result in build-check.log)
rem   engine  -> check.bat engine  (engine quick suite; result in build-check.log)
rem   bundle  -> the GitHub sync below, then git bundle create repo.bundle --all  (result in git-check.log)
rem   pull    -> the GitHub sync below, git pull --ff-only agent.bundle main, then git push (result in git-check.log)
rem GitHub sync, only on main: git pull --rebase --autostash, so the PC has what was pushed from elsewhere (SYNC: line).
rem On its own, about every 5 minutes (BUILD-43): git fetch, then git merge --ff-only origin/main, so this folder keeps up with
rem GitHub. Only on main with nothing uncommitted and no commit GitHub lacks; otherwise it leaves the folder alone and says so once.
rem If that brings in a new check-watch.bat, the watcher starts itself again.
rem Nothing else is ever run: any other content in the request file is ignored.
rem "pull" only fast-forwards: if your branch and the agent's have diverged it changes nothing.
rem Uncommitted changes: at start the watcher lists them and offers to commit them (and push);
rem while it runs it re-checks about once a minute and warns when files become uncommitted.
rem Close this window to stop it.
rem It runs from a copy in the temp folder, so an update may replace this file while the watcher is open.
setlocal
if defined WATCH_REPO goto :main
set "WATCH_REPO=%~dp0"
set "WATCH_COPY=%TEMP%\tcsim-check-watch-%RANDOM%.bat"
copy /y "%~f0" "%WATCH_COPY%" >nul
if errorlevel 1 (
  echo Could not copy the watcher to %TEMP%. Free some disk space and start it again.
  pause
  exit /b 1
)
"%WATCH_COPY%"

:main
set "REPO=%WATCH_REPO%"
set "WATCH_REPO="
cd /d "%REPO%"
title Claude check watcher (close to stop)
echo Watching for check-request.txt in %REPO%
echo Allowed requests: app, engine, bundle, pull. Close this window to stop.
echo.
set "TICK=0"
set "DIRTY="
set "PULLTICK=4"
set "PULLNOTE="

:startcheck
call :checkdirty
if not defined DIRTY goto :startclean
echo WARNING: these files have uncommitted changes. Agents work from a git bundle and will NOT see them:
git status --short
echo.
choice /c YN /m "Commit all of them now"
if errorlevel 2 goto :startdirty
set "MSG="
set /p "MSG=Commit message [Enter = Work before agent session]: "
if not defined MSG set "MSG=Work before agent session"
git add -A
git commit -q -m "%MSG%"
echo.
goto :startcheck

:startdirty
echo Not committed. Commit them before you start an agent conversation.
echo.
goto :loop

:startclean
echo Working tree clean: everything is committed.
git log --oneline -1
set "AHEAD=0"
for /f %%N in ('git rev-list --count @{u}..HEAD 2^>nul') do set "AHEAD=%%N"
if "%AHEAD%"=="0" goto :startpushed
echo %AHEAD% commit^(s^) are not on GitHub yet.
choice /c YN /m "Push to GitHub now"
if errorlevel 2 goto :startpushed
git push
:startpushed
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
call "%REPO%check.bat" app nopause
echo [%time%] Finished.
goto :wait

:runengine
echo [%time%] Request: engine tests
call "%REPO%check.bat" engine nopause
echo [%time%] Finished.
goto :wait

:runbundle
echo [%time%] Request: repo bundle
set "GLOG=%REPO%git-check.log"
echo Request: bundle > "%GLOG%"
call :sync
echo Uncommitted changes below are NOT in the bundle: >> "%GLOG%"
git status --short >> "%GLOG%" 2>&1
echo ---- >> "%GLOG%"
call :checkdirty
if defined DIRTY echo [%time%] WARNING: an agent took a bundle while you have uncommitted changes. It will tell you; commit them and it will ask again.
git bundle create repo.bundle --all >> "%GLOG%" 2>&1
if errorlevel 1 (echo RESULT: FAIL - bundle >> "%GLOG%") else (echo RESULT: PASS - bundle >> "%GLOG%")
echo [%time%] Finished.
goto :wait

:runpull
echo [%time%] Request: pull agent.bundle
set "GLOG=%REPO%git-check.log"
echo Request: pull > "%GLOG%"
if not exist "agent.bundle" (
  echo RESULT: FAIL - pull - agent.bundle not found >> "%GLOG%"
  goto :wait
)
call :sync
git pull --ff-only agent.bundle main >> "%GLOG%" 2>&1
if errorlevel 1 goto :pullfail
echo RESULT: PASS - pull >> "%GLOG%"
git log --oneline -3 >> "%GLOG%" 2>&1
rem Back the new commits up on GitHub at once. GIT_TERMINAL_PROMPT=0: never wait for a typed password.
echo [%time%] Pushing to GitHub...
set "GIT_TERMINAL_PROMPT=0"
git push -q >> "%GLOG%" 2>&1
if errorlevel 1 goto :pushfail
echo PUSH: OK >> "%GLOG%"
echo [%time%] Pushed to GitHub.
echo [%time%] Finished.
goto :wait

:pushfail
echo PUSH: FAIL - run git push yourself >> "%GLOG%"
echo [%time%] Push to GitHub FAILED. Run  git push  yourself; the commits are safe on this PC.
echo [%time%] Finished.
goto :wait

:pullfail
echo RESULT: FAIL - pull >> "%GLOG%"
git log --oneline -3 >> "%GLOG%" 2>&1
echo [%time%] Finished.
goto :wait

:wait
set /a TICK+=1
if %TICK% GEQ 12 call :periodic
timeout /t 5 /nobreak >nul
goto :loop

rem About once a minute: warn when the working tree turns dirty, and say when it is clean again.
:periodic
set "TICK=0"
set "WAS=%DIRTY%"
call :checkdirty
if defined DIRTY if not defined WAS call :warndirty
if not defined DIRTY if defined WAS echo [%time%] All changes are committed now.
set /a PULLTICK+=1
if %PULLTICK% GEQ 5 call :autopull
exit /b

rem Every 5th minute: bring main up to date, fast-forward only. Never touches uncommitted work, another branch or unpushed commits.
:autopull
set "PULLTICK=0"
set "BRANCH="
for /f "delims=" %%B in ('git rev-parse --abbrev-ref HEAD 2^>nul') do set "BRANCH=%%B"
if not "%BRANCH%"=="main" (
  call :pullnote "the folder is not on main"
  exit /b
)
rem .worktrees holds the agents' own copies, not work in this folder.
set "BUSY="
for /f "delims=" %%L in ('git status --porcelain -- . ":(exclude).worktrees" 2^>nul') do set "BUSY=1"
if defined BUSY (
  call :pullnote "there are uncommitted changes"
  exit /b
)
set "GIT_TERMINAL_PROMPT=0"
git fetch -q origin main >nul 2>&1
if errorlevel 1 (
  call :pullnote "GitHub could not be reached"
  exit /b
)
set "BEHIND=0"
for /f %%N in ('git rev-list --count HEAD..origin/main 2^>nul') do set "BEHIND=%%N"
if "%BEHIND%"=="0" (
  set "PULLNOTE="
  goto :newself
)
git merge-base --is-ancestor HEAD origin/main >nul 2>&1
if errorlevel 1 (
  call :pullnote "this PC has commits that are not on GitHub"
  exit /b
)
git merge --ff-only -q origin/main >nul 2>&1
if errorlevel 1 (
  call :pullnote "git refused the update"
  exit /b
)
set "PULLNOTE="
echo [%time%] Updated from GitHub: %BEHIND% new commit^(s^).

rem Starts the new watcher when check-watch.bat is no longer the file this copy was made from.
:newself
git diff --no-index --quiet "%WATCH_COPY%" "%REPO%check-watch.bat" >nul 2>&1
if errorlevel 2 exit /b
if not errorlevel 1 exit /b
echo [%time%] check-watch.bat changed: starting the new one.
"%REPO%check-watch.bat"

rem Says why the timed pull did nothing, once per reason.
:pullnote
if "%PULLNOTE%"=="%~1" exit /b
set "PULLNOTE=%~1"
echo [%time%] Not updated from GitHub: %~1. Trying again every 5 minutes.
exit /b

:warndirty
echo.
echo [%time%] WARNING: uncommitted changes. Agents will not see these until you commit them:
git status --short
echo To commit, run in PowerShell:  git add .   then   git commit -m "your message"
echo Or close this window and start it again: it offers to commit for you.
echo.
exit /b

rem Brings main up to date with GitHub. A rebase that stops on a conflict is undone, so the folder stays as it was.
:sync
set "BRANCH="
for /f "delims=" %%B in ('git rev-parse --abbrev-ref HEAD 2^>nul') do set "BRANCH=%%B"
if not "%BRANCH%"=="main" (
  echo SYNC: SKIPPED - the folder is not on main >> "%GLOG%"
  exit /b
)
set "GIT_TERMINAL_PROMPT=0"
git pull --rebase --autostash -q >> "%GLOG%" 2>&1
if errorlevel 1 goto :syncfail
echo SYNC: OK >> "%GLOG%"
exit /b

:syncfail
git rebase --abort >nul 2>&1
echo SYNC: FAIL - could not pull from GitHub >> "%GLOG%"
echo [%time%] Could not pull from GitHub. Run  git pull --rebase --autostash  yourself.
exit /b

rem Sets DIRTY=1 when git reports any uncommitted or untracked file that .gitignore does not hide.
:checkdirty
set "DIRTY="
for /f "delims=" %%L in ('git status --porcelain 2^>nul') do set "DIRTY=1"
exit /b
