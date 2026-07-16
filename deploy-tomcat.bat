@echo off
chcp 65001 >nul
set CATALINA_HOME=C:\Users\HONOR\ZCodeProject\apache-tomcat-9.0.120\apache-tomcat-9.0.120
cd /d "%CATALINA_HOME%"

echo ============================================================
echo   部署 air-oracle-server 到 Tomcat 9 (端口 8088, UTF-8)
echo ============================================================

echo.
echo [1/4] 停止占用 8088 的旧进程...
for /f "tokens=5" %%a in ('netstat -ano ^| findstr ":8088" ^| findstr LISTENING') do (
  echo     停止 PID=%%a
  taskkill /PID %%a /F >nul 2>&1
)

echo.
echo [2/4] 停止已在跑的 Tomcat（如有）...
call bin\shutdown.bat >nul 2>&1
timeout /t 3 /nobreak >nul

echo.
echo [3/4] 清理旧 ROOT 目录（让 Tomcat 重新解压 ROOT.war）...
rd /s /q webapps\ROOT 2>nul

echo.
echo [4/4] 启动 Tomcat（控制台已切 UTF-8，中文不乱码）...
call bin\catalina.bat run

echo.
echo 等待约 20 秒后访问： http://localhost:8088/prototype.html
echo 日志文件（UTF-8，记事本打开不乱码）： logs\catalina.今日.log
echo.
pause

