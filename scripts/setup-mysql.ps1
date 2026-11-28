param([string]$MysqlExe = 'E:\MySQL\bin\mysql.exe')
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
$projectRoot = Split-Path $PSScriptRoot -Parent
$privateDir = Join-Path $projectRoot '.runtime'
New-Item -ItemType Directory -Path $privateDir -Force | Out-Null
$currentSid = [System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value
& icacls.exe $privateDir /inheritance:r /grant:r ('*' + $currentSid + ':(OI)(CI)F') '*S-1-5-18:(OI)(CI)F' '*S-1-5-32-544:(OI)(CI)F' | Out-Null
if ($LASTEXITCODE -ne 0) { throw '无法设置项目配置目录权限' }
$form = New-Object Windows.Forms.Form
$form.Text = '口腔诊所系统数据库配置'
$form.ClientSize = New-Object Drawing.Size(450,215)
$form.StartPosition = 'CenterScreen'
$form.FormBorderStyle = 'FixedDialog'
$form.MaximizeBox = $false
$label = New-Object Windows.Forms.Label
$label.Text = "请输入你安装 MySQL 时设置的 root 密码。`r`n密码仅在本机使用，不会发送到聊天。"
$label.Location = New-Object Drawing.Point(22,20)
$label.Size = New-Object Drawing.Size(410,48)
$box = New-Object Windows.Forms.TextBox
$box.Location = New-Object Drawing.Point(22,80)
$box.Size = New-Object Drawing.Size(405,26)
$box.UseSystemPasswordChar = $true
$button = New-Object Windows.Forms.Button
$button.Text = '创建项目数据库'
$button.Location = New-Object Drawing.Point(245,133)
$button.Size = New-Object Drawing.Size(182,36)
$button.DialogResult = [Windows.Forms.DialogResult]::OK
$form.AcceptButton = $button
$form.Controls.AddRange(@($label,$box,$button))
try {
 if (!(Test-Path -LiteralPath $MysqlExe)) { throw '找不到 MySQL 客户端，请检查 E:\MySQL\bin\mysql.exe' }
 if ((Test-Path -LiteralPath (Join-Path $privateDir 'mysql.properties'))) { [Windows.Forms.MessageBox]::Show('本项目已配置数据库。原配置保留。','提示') | Out-Null; exit 0 }
 if ($form.ShowDialog() -ne [Windows.Forms.DialogResult]::OK) { exit 0 }
 $rootPassword = $box.Text
 if ($rootPassword.Contains("`n") -or $rootPassword.Contains("`r")) { throw '密码包含不支持的换行符' }
 $credentialFile = Join-Path $privateDir ('root-' + [guid]::NewGuid().ToString('N') + '.cnf')
 $escapedPassword = $rootPassword.Replace('\','\\').Replace('"','\"')
 $clientConfig = "[client]`nuser=root`npassword=`"$escapedPassword`"`nhost=127.0.0.1`nport=3306`nprotocol=TCP`n"
 [IO.File]::WriteAllText($credentialFile,$clientConfig,(New-Object Text.UTF8Encoding($false)))
 $rootPassword = $null; $box.Clear(); $clientConfig=$null
 Push-Location -LiteralPath $privateDir
 $pushed = $true
 $existingTables = & $MysqlExe ("--defaults-extra-file=" + [IO.Path]::GetFileName($credentialFile)) --batch --skip-column-names --execute="SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='dental'" 2>&1
 if ($LASTEXITCODE -ne 0) { throw ('MySQL连接失败：' + ($existingTables -join "`n")) }
 if ([int]($existingTables | Select-Object -Last 1) -gt 0) { throw 'dental 数据库中已有表。为避免覆盖，请先由开发者核对已有数据。' }
 $bytes = New-Object byte[] 24
 $rng = [Security.Cryptography.RandomNumberGenerator]::Create(); $rng.GetBytes($bytes); $rng.Dispose()
 $appPassword = [Convert]::ToBase64String($bytes)
 $appUser = 'dental_' + [guid]::NewGuid().ToString('N').Substring(0,8)
 $sql = "CREATE DATABASE IF NOT EXISTS dental CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; CREATE USER '$appUser'@'localhost' IDENTIFIED BY '$appPassword'; GRANT ALL PRIVILEGES ON dental.* TO '$appUser'@'localhost';"
 $result = $sql | & $MysqlExe ("--defaults-extra-file=" + [IO.Path]::GetFileName($credentialFile)) --default-character-set=utf8mb4 2>&1
 if ($LASTEXITCODE -ne 0) { throw ('创建失败：' + ($result -join "`n")) }
 $properties = "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/dental?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai`nspring.datasource.username=$appUser`nspring.datasource.password=$appPassword`napp.demo=true`napp.allowed-origins=http://localhost:5173,http://localhost:5174`n"
 [IO.File]::WriteAllText((Join-Path $privateDir 'mysql.properties'),$properties,(New-Object Text.UTF8Encoding($false)))
 [IO.File]::WriteAllText((Join-Path $privateDir 'mysql-ready.txt'),('数据库配置成功 '+(Get-Date).ToString('s')),(New-Object Text.UTF8Encoding($false)))
 [Windows.Forms.MessageBox]::Show('已创建 dental 数据库和专用账号。配置保存在E盘项目内，root密码未保留。','配置成功') | Out-Null
} catch {
 [IO.File]::WriteAllText((Join-Path $projectRoot '.build-cache/setup-error.txt'),$_.Exception.Message,(New-Object Text.UTF8Encoding($false)))
 [Windows.Forms.MessageBox]::Show($_.Exception.Message,'配置未完成') | Out-Null
 exit 1
} finally {
 if ($credentialFile -and (Test-Path -LiteralPath $credentialFile)) { Remove-Item -LiteralPath $credentialFile -Force }
 if ($pushed) { Pop-Location }
 $form.Dispose()
}