@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Vé xe nhanh - Kiểm thử tự động
echo ============================================================
echo   VE XE NHANH - KIEM THU TU DONG
echo ============================================================
if not exist "target\classes\com\bus\test\SystemIntegrationTest.class" (
    call mvn compile
    if errorlevel 1 exit /b 1
)
echo [1] Kiem thu tich hop TCP/UDP (SystemIntegrationTest)
echo [2] Kiem thu chong trung ghe 10 tinh huong (ConcurrencyBookingTest)
echo [3] Kiem thu dong bo Java RMI 2 node (RmiSyncIntegrationTest)
set /p CH="Chon bai test (1/2/3): "
if "%CH%"=="2" (
    java -Dfile.encoding=UTF-8 -cp "target\classes;lib\*" com.bus.test.ConcurrencyBookingTest
) else if "%CH%"=="3" (
    java -Dfile.encoding=UTF-8 -cp "target\classes;lib\*" com.bus.test.RmiSyncIntegrationTest
) else (
    java -Dfile.encoding=UTF-8 -cp "target\classes;lib\*" com.bus.test.SystemIntegrationTest
)
pause
