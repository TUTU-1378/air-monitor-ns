@echo off
REM 每日凌晨1:00 定时预生成风场数据。
REM 1) 启动后端（若未运行） 2) 预生成最近7天风场（补缺）+ 默认wind-field.json
REM 由 Windows 任务计划程序在 01:00 触发。

set JAVA_HOME=D:\HJ\JDK\jdk1.8
set PATH=%JAVA_HOME%\bin;%PATH%
set MAVEN=D:\HJ\apache-maven-3.8.8\bin\mvn.cmd
set PROJ=C:\Users\HONOR\ZCodeProject
set ORACLE_HOST=19.130.162.67
set ORACLE_PORT=1521
set ORACLE_SERVICE=orcl
set ORACLE_USER=tenv
set ORACLE_PASSWORD=solution#2017

cd /d "%PROJ%"

REM 检查后端是否在跑（8088端口），未运行则启动
netstat -ano | findstr "8088" | findstr "LISTENING" >nul 2>&1
if errorlevel 1 (
  echo [%date% %time%] 后端未运行，启动中...
  start "" /B cmd /c "cd /d %PROJ%\server && set JAVA_HOME=%JAVA_HOME%&& set ORACLE_HOST=%ORACLE_HOST%&& set ORACLE_PORT=%ORACLE_PORT%&& set ORACLE_SERVICE=%ORACLE_SERVICE%&& set ORACLE_USER=%ORACLE_USER%&& set ORACLE_PASSWORD=%ORACLE_PASSWORD%&& %MAVEN% -o spring-boot:run"
  REM 等待后端启动
  timeout /t 30 /nobreak >nul
)

REM 预生成最近7天风场 + 默认wind-field.json
echo [%date% %time%] 开始预生成风场...
node "%PROJ%\_tools\precompute-wind.cjs" 7 >> "%PROJ%\_tools\wind-cron.log" 2>&1

REM 同步生成的文件到 target/classes（运行时静态资源目录）
echo [%date% %time%] 同步到 target/classes... >> "%PROJ%\_tools\wind-cron.log" 2>&1
xcopy /Y /D "%PROJ%\server\src\main\resources\static\vendor\data\wind-field*.json" "%PROJ%\server\target\classes\static\vendor\data\" >> "%PROJ%\_tools\wind-cron.log" 2>&1

echo [%date% %time%] 完成。 >> "%PROJ%\_tools\wind-cron.log" 2>&1
