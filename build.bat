@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Vé xe nhanh - Biên dịch dự án
echo ============================================================
echo   VE XE NHANH - BIEN DICH DU AN (MAVEN)
echo ============================================================
call mvn compile
if %ERRORLEVEL% equ 0 (
    echo.
    echo [OK] Bien dich thanh cong!
) else (
    echo.
    echo [ERROR] Co loi bien dich!
)
pause
