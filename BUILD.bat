@echo off
setlocal
cd /d "%~dp0"

echo ============================================================
echo  NoLimitMeeps Aura - local build
echo ============================================================
echo.

where java >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java was not found on your PATH.
    echo.
    echo Install JDK 25 from https://adoptium.net/temurin/releases/?version=25
    echo then run this file again.
    echo.
    pause
    exit /b 1
)

echo Using Java:
java -version
echo.
echo Building - the first run downloads Minecraft 26.2 (~1 GB) and can take 10+ minutes.
echo.

call gradlew.bat build --stacktrace

echo.
echo ============================================================
if exist "build\libs\nolimitmeepsaura-1.0.0.jar" (
    echo  BUILD SUCCESSFUL
    echo.
    echo  Your mod jar is here:
    echo    %CD%\build\libs\nolimitmeepsaura-1.0.0.jar
    echo.
    echo  Copy ONLY that file into .minecraft\mods
    echo  ^(do not copy the -sources.jar^)
) else (
    echo  BUILD FAILED - no jar was produced.
    echo.
    echo  Scroll up in this window and copy the text starting at "FAILURE:"
    echo  or the first line that says "error:".
)
echo ============================================================
echo.
pause
