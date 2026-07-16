@echo off
:: jdk-switch.bat — 在当前 PowerShell/CMD 会话内切换 JDK
:: 用法：
::   jdk-switch 16   使用 jdk-16
::   jdk-switch 8    使用 jdk1.8
::   jdk-switch      查看当前与可选 JDK

setlocal
set "BASE=D:\HJ\JDK"

if "%~1"=="" goto :show

if /i "%~1"=="16" (
    set "JAVA_HOME=%BASE%\jdk-16"
    set "PATH=%JAVA_HOME%\bin;%PATH%"
    echo 已切换到 JDK 16
    "%JAVA_HOME%\bin\java.exe" -version
    goto :end
)

if /i "%~1"=="8" (
    set "JAVA_HOME=%BASE%\jdk1.8"
    set "PATH=%JAVA_HOME%\bin;%PATH%"
    echo 已切换到 JDK 1.8
    "%JAVA_HOME%\bin\java.exe" -version
    goto :end
)

echo 未知参数: %~1
goto :show

:show
echo 当前 JAVA_HOME=%JAVA_HOME%
echo.
echo 可用版本：
dir /b "%BASE%" | findstr /r "^jdk"
echo.
echo 用法： jdk-switch 16 ^| jdk-switch 8

:end
endlocal
