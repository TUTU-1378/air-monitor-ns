# jdk-switch.ps1 — 在当前 PowerShell 会话内切换 JDK
# 用法：
#   . .\jdk-switch.ps1 ; Use-Jdk 16
#   . .\jdk-switch.ps1 ; Use-Jdk 8
#   . .\jdk-switch.ps1 ; Show-Jdk

$env:JDK_BASE = 'D:\HJ\JDK'

function Show-Jdk {
    Write-Host "当前 JAVA_HOME = $env:JAVA_HOME" -ForegroundColor Cyan
    $sub = Get-ChildItem -Path $env:JDK_BASE -Directory -Filter 'jdk*' | Select-Object -ExpandProperty Name
    Write-Host ("可用版本: " + ($sub -join ', ')) -ForegroundColor Yellow
    if ($env:JAVA_HOME) {
        & "$env:JAVA_HOME\bin\java.exe" -version 2>&1 | Out-Host
    }
}

function Use-Jdk {
    param([Parameter(Mandatory)][ValidateSet('16','8','19','21')][string]$Version)
    $map = @{ '16'='jdk-16'; '8'='jdk1.8'; '19'='jdk-19'; '21'='jdk-21' }
    $dir = Join-Path $env:JDK_BASE $map[$Version]
    if (-not (Test-Path $dir)) {
        Write-Host "未找到: $dir" -ForegroundColor Red
        return
    }
    $env:JAVA_HOME = $dir
    $env:Path = "$dir\bin;$env:Path"
    Write-Host "已切换到 JDK $Version => $dir" -ForegroundColor Green
    & "$dir\bin\java.exe" -version 2>&1 | Out-Host
}

Set-Alias -Name jdk -Value Use-Jdk -Scope Global
