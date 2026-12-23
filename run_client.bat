@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Vé xe nhanh - Desktop Client
echo ============================================================
echo   VE XE NHANH - MO GIAO DIEN DESKTOP CLIENT
echo ============================================================
if not exist "target\classes\com\bus\client\ClientMain.class" (
    echo [i] Chua co target\classes, dang bien dich...
    call mvn compile
    if errorlevel 1 (
        echo [ERROR] Bien dich that bai!
        pause
        exit /b 1
    )
)
java -Dfile.encoding=UTF-8 -cp "target\classes;lib\*" com.bus.client.ClientMain
pause
