param([switch]$NoBrowser)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path $PSScriptRoot -Parent
$privateDir=Join-Path $projectRoot '.runtime'
$logDir=Join-Path $projectRoot '.build-cache'
New-Item -ItemType Directory -Path $logDir -Force | Out-Null
if (!(Test-Path -LiteralPath (Join-Path $privateDir 'mysql.properties'))) { throw '请先运行配置数据库.cmd。' }
if (!(Test-Path -LiteralPath (Join-Path $projectRoot 'backend/target/dental-backend-1.0.0.jar'))) { throw '未找到后端程序，请先运行构建系统.cmd。' }
$java=if(Test-Path -LiteralPath 'D:/java/bin/java.exe'){'D:/java/bin/java.exe'}elseif($env:JAVA_HOME){Join-Path $env:JAVA_HOME 'bin/java.exe'}else{(Get-Command java -ErrorAction Stop).Source}
$alreadyRunning=$false
try {$health=Invoke-RestMethod 'http://127.0.0.1:8080/api/health' -TimeoutSec 2;$alreadyRunning=($health.status -eq 'UP' -and $health.application -eq 'dental')}catch{}
if(!$alreadyRunning){
 $proc=Start-Process -FilePath $java -ArgumentList @('-Dfile.encoding=UTF-8','-jar','target/dental-backend-1.0.0.jar','--spring.profiles.active=mysql','--spring.config.additional-location=file:../.runtime/mysql.properties') -WorkingDirectory (Join-Path $projectRoot 'backend') -RedirectStandardOutput (Join-Path $logDir 'server.log') -RedirectStandardError (Join-Path $logDir 'server-error.log') -WindowStyle Hidden -PassThru
 $proc.Refresh()
 @{pid=$proc.Id;started=$proc.StartTime.ToUniversalTime().ToString('o')} | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $privateDir 'server-process.json') -Encoding utf8
 $ok=$false
 for($i=0;$i -lt 45;$i++){Start-Sleep -Seconds 1;try{$health=Invoke-RestMethod 'http://127.0.0.1:8080/api/health' -TimeoutSec 1;if($health.status -eq 'UP' -and $health.application -eq 'dental'){$ok=$true;break}}catch{};if($proc.HasExited){break}}
 if(!$ok){throw '服务启动未成功，请查看 .build-cache/server.log 和 server-error.log。'}
}
Write-Host '患者端：http://127.0.0.1:8080/user/'
Write-Host '工作后台：http://127.0.0.1:8080/admin/'
if(!$NoBrowser){Start-Process 'http://127.0.0.1:8080/user/'}