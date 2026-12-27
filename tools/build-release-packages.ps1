# 一键生成「在线模式安装包」与「离线完整版安装包（内嵌 Linux x64 便携 JRE 17）」
param(
  [string]$Version = "2.0.0",
  [string]$GithubRepo = "",
  [switch]$SkipJre
)
$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$OutDir = Join-Path $Root "dist-release"
if (Test-Path $OutDir) { Remove-Item $OutDir -Recurse -Force }
New-Item -ItemType Directory -Path $OutDir -Force | Out-Null

Write-Host "==> [1/4] 构建前端 (Vite MPA) 与后端纯净生产单 JAR"
& pwsh (Join-Path $Root "tools\build-all.ps1")
if ($LASTEXITCODE -ne 0) { throw "build-all.ps1 失败" }

function Copy-CommonPayload($DestDir) {
  New-Item -ItemType Directory -Path (Join-Path $DestDir "web") -Force | Out-Null
  Copy-Item (Join-Path $Root "backend\target\hdqn-platform.jar") (Join-Path $DestDir "hdqn-platform.jar") -Force
  Copy-Item (Join-Path $Root "frontend\dist\*") (Join-Path $DestDir "web") -Recurse -Force
  Copy-Item (Join-Path $Root "deploy") (Join-Path $DestDir "deploy") -Recurse -Force
  Copy-Item (Join-Path $Root "install.sh") (Join-Path $DestDir "install.sh") -Force
  Copy-Item (Join-Path $Root "README.md") (Join-Path $DestDir "README.md") -Force
  Copy-Item (Join-Path $Root "docs") (Join-Path $DestDir "docs") -Recurse -Force
  Remove-Item (Join-Path $DestDir "deploy\.env") -Force -ErrorAction SilentlyContinue
  Remove-Item (Join-Path $DestDir "deploy\install.conf") -Force -ErrorAction SilentlyContinue
  Remove-Item (Join-Path $DestDir "deploy\backups") -Recurse -Force -ErrorAction SilentlyContinue
  $shFiles = @(Get-Item (Join-Path $DestDir "install.sh")) + @(Get-ChildItem (Join-Path $DestDir "deploy\scripts") -Filter "*.sh")
  foreach ($f in $shFiles) {
    $raw = [IO.File]::ReadAllText($f.FullName) -replace "`r`n", "`n" -replace "`r", "`n"
    [IO.File]::WriteAllText($f.FullName, $raw, (New-Object System.Text.UTF8Encoding($false)))
  }
}

# 1. 在线模式预构建包（上传 GitHub Release 或自有站点供在线脚本高速拉取）
Write-Host "==> [2/4] 生成在线模式预构建包 hdqn-release-linux-amd64.tar.gz"
$StageOnline = Join-Path $OutDir "hdqn-release-linux-amd64"
Copy-CommonPayload $StageOnline
$OnlineManifest = @{
  name = "hdqn-platform"
  version = $Version
  mode = "online-release"
  builtAt = (Get-Date).ToString("o")
  withJre = $false
  withDockerImages = $false
  withDockerDebs = $false
} | ConvertTo-Json
[IO.File]::WriteAllText((Join-Path $StageOnline "offline-manifest.json"), $OnlineManifest, (New-Object System.Text.UTF8Encoding($false)))
tar -czf (Join-Path $OutDir "hdqn-release-linux-amd64.tar.gz") -C $OutDir "hdqn-release-linux-amd64"
if ($LASTEXITCODE -ne 0) { throw "打包在线预构建包失败" }
Remove-Item $StageOnline -Recurse -Force

# 2. 在线一键引导脚本 hdqn-online-install.sh
Write-Host "==> [3/4] 生成在线一键引导脚本 hdqn-online-install.sh"
$installLines = [IO.File]::ReadAllLines((Join-Path $Root "install.sh"))
$body = ($installLines | Select-Object -Skip 2) -join "`n"
$onlineHeader = @"
#!/usr/bin/env bash
# HDQN 综合管理平台 · 在线模式一键安装脚本 (v$Version)
# 将本脚本与 hdqn-release-linux-amd64.tar.gz 一并上传至 GitHub Release 后，
# 在服务器上直接执行：HDQN_GITHUB_REPO=<你的GitHub用户名/仓库名> bash hdqn-online-install.sh
set -euo pipefail
export HDQN_GITHUB_REPO="`${HDQN_GITHUB_REPO:-$GithubRepo}"
export HDQN_RELEASE_VERSION="`${HDQN_RELEASE_VERSION:-latest}"
"@ -replace "`r`n", "`n"
[IO.File]::WriteAllText((Join-Path $OutDir "hdqn-online-install.sh"), ($onlineHeader + "`n" + $body + "`n"), (New-Object System.Text.UTF8Encoding($false)))

# 3. 离线完整安装包（默认内嵌 Linux x64 便携 Temurin JRE 17）
Write-Host "==> [4/4] 生成离线完整安装包 hdqn-offline-$Version-linux-amd64.tar.gz"
$OffName = "hdqn-offline-$Version-linux-amd64"
$StageOff = Join-Path $OutDir $OffName
Copy-CommonPayload $StageOff
$hasJre = $false
if (-not $SkipJre) {
  $jreTar = Join-Path $env:TEMP "temurin-jre17-linux-x64.tar.gz"
  $urls = @(
    "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jre/hotspot/normal/eclipse",
    "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/17/jre/x64/linux/OpenJDK17U-jre_x64_linux_hotspot_17.0.14_7.tar.gz"
  )
  foreach ($u in $urls) {
    try {
      Write-Host "  尝试下载便携 Linux x64 JRE 17：$u"
      Invoke-WebRequest -Uri $u -OutFile $jreTar -TimeoutSec 120
      $jreDest = Join-Path $StageOff "runtime\jre17"
      New-Item -ItemType Directory -Path $jreDest -Force | Out-Null
      tar -xzf $jreTar --strip-components=1 -C $jreDest
      if (Test-Path (Join-Path $jreDest "bin\java")) {
        $hasJre = $true
        break
      }
    } catch {
      Write-Host "  下载失败，尝试备用源..."
    }
  }
  Remove-Item $jreTar -Force -ErrorAction SilentlyContinue
}
$OffManifest = @{
  name = "hdqn-platform"
  version = $Version
  mode = "offline-bundle"
  builtAt = (Get-Date).ToString("o")
  withJre = $hasJre
  withDockerImages = $false
  withDockerDebs = $false
} | ConvertTo-Json
[IO.File]::WriteAllText((Join-Path $StageOff "offline-manifest.json"), $OffManifest, (New-Object System.Text.UTF8Encoding($false)))
tar -czf (Join-Path $OutDir "$OffName.tar.gz") -C $OutDir $OffName
if ($LASTEXITCODE -ne 0) { throw "打包离线完整包失败" }
Remove-Item $StageOff -Recurse -Force

# 生成 SHA256SUMS.txt
$sums = @()
foreach ($f in @("hdqn-online-install.sh", "hdqn-release-linux-amd64.tar.gz", "$OffName.tar.gz")) {
  $h = (Get-FileHash (Join-Path $OutDir $f) -Algorithm SHA256).Hash.ToLower()
  $sums += "$h  $f"
}
[IO.File]::WriteAllText((Join-Path $OutDir "SHA256SUMS.txt"), (($sums -join "`n") + "`n"), (New-Object System.Text.UTF8Encoding($false)))

Write-Host ""
Write-Host "=== 构建完成（withJre=$hasJre）==="
Get-ChildItem $OutDir | Select-Object Name,@{N='SizeMB';E={[Math]::Round($_.Length/1MB,2)}}
