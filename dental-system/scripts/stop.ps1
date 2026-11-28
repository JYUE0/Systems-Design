$ErrorActionPreference='Stop'
$projectRoot=Split-Path $PSScriptRoot -Parent
$stateFile=Join-Path $projectRoot '.runtime/server-process.json'
if(!(Test-Path -LiteralPath $stateFile)){Write-Host '未找到本项目的启动记录。';exit 0}
$stateJson=Get-Content -LiteralPath $stateFile -Raw
$state=$stateJson | ConvertFrom-Json
$recordedStart=[DateTimeOffset]::Parse([regex]::Match($stateJson,'"started"\s*:\s*"([^"]+)"').Groups[1].Value)
$p=Get-Process -Id $state.pid -ErrorAction SilentlyContinue
if(!$p){Write-Host '系统已停止。';exit 0}
if($p.ProcessName -ne 'java' -or $p.StartTime.ToUniversalTime().Ticks -ne $recordedStart.UtcDateTime.Ticks){throw '进程与本项目启动记录不一致，未执行停止。'}
Stop-Process -Id $p.Id
Write-Host '口腔诊所系统已停止，MySQL服务保持运行。'