@echo off
rem check.bat - compile / test check that Claude agents read through build-check.log
rem Double-click it (or run it from a terminal) after a commit that touches app/ files.
rem   check.bat          -> gradlew :app:compileDebugKotlin
rem   check.bat engine   -> gradlew :engine:test   (quick suite, times in docs/testing.md)
rem It runs only these two fixed Gradle commands and writes build-check.log next to itself.
setlocal
cd /d "%~dp0"
set "LOG=%~dp0build-check.log"
set "WHAT=app"
if /I "%~1"=="engine" set "WHAT=engine"

rem This project's Gradle (8.14.3) and Kotlin (2.2.20) need JDK 17 to 24. Android Studio's own jbr is JDK 25 and fails.
rem Order: JAVA_HOME if set, then JDK 21 in Program Files\Java, then Android Studio's jbr (last resort).
if not defined JAVA_HOME (
  if exist "%ProgramFiles%\Java\jdk-21\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Java\jdk-21"
)
if not defined JAVA_HOME (
  if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
)
if not defined JAVA_HOME (
  echo RESULT: NOT RUN - no JDK found. Set JAVA_HOME to a JDK 17 to 24 folder, for example C:\Program Files\Java\jdk-21. > "%LOG%"
  type "%LOG%"
  goto :end
)

echo Check: %WHAT% > "%LOG%"
echo Started: %date% %time% >> "%LOG%"
echo JAVA_HOME: %JAVA_HOME% >> "%LOG%"
"%JAVA_HOME%\bin\java.exe" -version >> "%LOG%" 2>&1
echo ---- gradle output ---- >> "%LOG%"

if "%WHAT%"=="engine" (
  call gradlew.bat :engine:test --console=plain >> "%LOG%" 2>&1
) else (
  call gradlew.bat :app:compileDebugKotlin --console=plain >> "%LOG%" 2>&1
)
set "CODE=%ERRORLEVEL%"

echo ---- end of gradle output ---- >> "%LOG%"
echo Finished: %date% %time% >> "%LOG%"
if "%CODE%"=="0" (
  echo RESULT: PASS - %WHAT% - exit code 0 >> "%LOG%"
) else (
  echo RESULT: FAIL - %WHAT% - exit code %CODE% >> "%LOG%"
)
echo.
findstr /B "RESULT:" "%LOG%"
echo Full output: %LOG%

:end
if /I not "%~2"=="nopause" pause
endlocal
