@echo off
setlocal
cd /d "%~dp0"
set "JDK_BIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JDK_BIN=%JAVA_HOME%\bin"
if not defined JDK_BIN if exist "%ProgramFiles%\Java\latest\bin\javac.exe" set "JDK_BIN=%ProgramFiles%\Java\latest\bin"
if defined JDK_BIN set "PATH=%JDK_BIN%;%PATH%"
where javac >nul 2>nul
if errorlevel 1 (
  echo Java JDK 17 or newer was not found. Install a JDK and try again.
  pause
  exit /b 1
)
if not exist out mkdir out
javac -encoding UTF-8 -d out MorseCodeTranslator.java
if errorlevel 1 (
  echo.
  echo Could not build the translator. Install a Java JDK 17 or newer and try again.
  pause
  exit /b 1
)
java -cp out MorseCodeTranslator
if errorlevel 1 pause
