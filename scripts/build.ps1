$ErrorActionPreference='Stop'
$projectRoot=Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $projectRoot
$env:JAVA_HOME=if(Test-Path -LiteralPath 'D:/java/bin/javac.exe'){'D:/java'}else{$env:JAVA_HOME}
$node=if(Get-Command node -ErrorAction SilentlyContinue){(Get-Command node).Source}else{Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/node/bin/node.exe'}
$pnpm=if(Get-Command pnpm -ErrorAction SilentlyContinue){(Get-Command pnpm).Source}else{Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/bin/fallback/pnpm.cmd'}
$maven=if(Get-Command mvn -ErrorAction SilentlyContinue){(Get-Command mvn).Source}else{'D:/IntelliJ IDEA 2026.1.1/plugins/maven/lib/maven3/bin/mvn.cmd'}
& $pnpm install --frozen-lockfile
if($LASTEXITCODE -ne 0){throw '前端依赖安装失败'}
& $node 'node_modules/vite/bin/vite.js' build --config dental-user/vite.config.js
if($LASTEXITCODE -ne 0){throw '患者端构建失败'}
& $node 'node_modules/vite/bin/vite.js' build --config dental-admin/vite.config.js
if($LASTEXITCODE -ne 0){throw '工作后台构建失败'}
if(Test-Path -LiteralPath (Join-Path $projectRoot '.runtime/server-process.json')){& powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'stop.ps1');if($LASTEXITCODE -ne 0){throw '停止旧版服务失败，未执行打包'}}
& $maven ('-Dmaven.repo.local='+ (Join-Path $projectRoot '.build-cache/m2')) -f backend/pom.xml -B package
if($LASTEXITCODE -ne 0){throw '后端构建或测试失败'}
Write-Host '构建完成，可双击启动系统.cmd。'