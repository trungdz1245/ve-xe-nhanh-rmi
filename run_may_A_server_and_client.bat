@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Vé xe nhanh - Máy A (Client + Server)
echo ============================================================
echo   VE XE NHANH - MAY A (CHAY CA SERVER VA CLIENT)
echo ============================================================
echo.
set /p PEER_IP="Nhap IP LAN cua May B (bo trong neu chi test 1 may): "
if "%PEER_IP%"=="" set PEER_IP=127.0.0.1

echo.
echo [1/2] Khoi dong Server May A (HTTP 8080, TCP 8888, UDP 8889, RMI 1099)...
echo       Dong bo RMI Peer tro toi: %PEER_IP%:1099
start "VeXeNhanh - SERVER MAY A" cmd /k "cd /d "%~dp0" && mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Drmi.peer.host=%PEER_IP% -Drmi.peer.port=1099""

echo [2/2] Cho 10 giay de Server A san sang, sau do mo Desktop Client...
timeout /t 10 /nobreak >nul
start "VeXeNhanh - CLIENT MAY A" cmd /c "%~dp0run_client.bat"

echo.
echo Da khoi chay!
echo - Desktop Client: dang mo (chon IP May A hoac May B)
echo - Web Client 2 may: http://localhost:8080/client.html
echo - Web Dat ve:       http://localhost:8080
pause
