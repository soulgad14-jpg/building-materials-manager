@echo off
chcp 65001 >nul
cd /d "%~dp0"
if not exist out mkdir out
dir /s /b src\*.java > out\sources.txt
javac -encoding UTF-8 -cp "lib\*" -d out @out\sources.txt
if errorlevel 1 (
  echo Compilation failed! Make sure JDK 17+ is installed.
  pause
  exit /b 1
)
echo Starting Building Materials Shop Manager (Java + SQL) on http://localhost:8080 ...
start "" http://localhost:8080
java -cp "out;lib\*" com.shopmanager.Main
pause
