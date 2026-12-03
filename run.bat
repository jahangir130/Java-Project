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
if not exist lib\sqlite-jdbc-3.54.1.0.jar (
  echo SQLite driver is missing. Re-download the complete project folder.
  pause
  exit /b 1
)
if not exist lib\slf4j-api-1.7.36.jar (
  echo SQLite logging libraries are missing. Re-download the complete project folder.
  pause
  exit /b 1
)
if not exist lib\slf4j-nop-1.7.36.jar (
  echo SQLite logging libraries are missing. Re-download the complete project folder.
  pause
  exit /b 1
)
javac -encoding UTF-8 -sourcepath src\main\java -d out src\main\java\com\morsestudio\MorseStudio.java
if errorlevel 1 (
  echo.
  echo Could not build the translator. Install a Java JDK 17 or newer and try again.
  pause
  exit /b 1
)
java -cp "out;lib\sqlite-jdbc-3.54.1.0.jar;lib\slf4j-api-1.7.36.jar;lib\slf4j-nop-1.7.36.jar" com.morsestudio.MorseStudio
if errorlevel 1 pause
