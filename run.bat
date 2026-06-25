@echo off
:menu_start
cls
echo ======================================================================
echo  SMARTROUTE MUNICIPAL SYSTEM LAUNCHER (JAVA EDITION)
echo ======================================================================
echo.
echo [1] Compile All Java Sources
echo [2] Launch Web Server Backend (port 5000)
echo [3] Launch Interactive Terminal Menu App (Spec B)
echo [4] Launch Command-Line Interactive Engine (Spec A)
echo [5] Execute Automated 8-Phase Verification Runner
echo [6] Exit Launcher
echo.
set /p opt="Select launcher option [1-6]: "

if "%opt%"=="1" goto compile
if "%opt%"=="2" goto server
if "%opt%"=="3" goto menu
if "%opt%"=="4" goto cli
if "%opt%"=="5" goto verify
if "%opt%"=="6" goto exit
goto menu_start

:compile
echo.
echo Compiling all source files to bin/...
if not exist bin mkdir bin
javac -d bin src/smartroute/core/*.java src/smartroute/util/*.java src/smartroute/server/*.java src/smartroute/cli/*.java
if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Compilation failed.
    pause
    goto menu_start
)
echo [SUCCESS] Compilation completed successfully.
pause
goto menu_start

:server
echo.
echo Starting Web Server Backend...
java -cp bin smartroute.server.AppServer
pause
goto menu_start

:menu
echo.
echo Starting Interactive Console Menu App...
java -cp bin smartroute.cli.MenuApp
pause
goto menu_start

:cli
echo.
echo Starting Command-Line Interactive Engine...
java -cp bin smartroute.cli.CLIApp
pause
goto menu_start

:verify
echo.
echo Running Automated 8-Phase Verification...
java -cp bin smartroute.cli.VerifyRunner
pause
goto menu_start

:exit
echo Exiting Launcher.
