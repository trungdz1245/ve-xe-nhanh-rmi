@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ============================================================
echo   VE XE NHANH - MAY B (CHAY SERVER DOI UNG)
echo ============================================================
echo.
set /p PEER_IP="Nhap IP LAN cua May A (xem bang lenh ipconfig tren May A): "
if "%PEER_IP%"=="" set PEER_IP=127.0.0.1

echo.
echo Dang khoi dong Server May B (HTTP 8080, TCP 8888, UDP 8889, RMI 1099)...
echo Dong bo RMI 2 chieu voi May A: %PEER_IP%:1099
echo.
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Drmi.peer.host=%PEER_IP% -Drmi.peer.port=1099"
pause
