# 构建 HDQN 离线完整安装包（Windows PowerShell）
# 用法：pwsh tools/build-offline-bundle.ps1
$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$Version = "2.0.0"
$OutDir = Join-Path $Root "dist-release"
$StageName = "hdqn-offline-$Version-linux-amd64"
$Stage = Join-Path $OutDir $StageName
$Tarball = Join-Path $OutDir "$StageName.tar.gz"

if (Test-Path $Stage) { Remove-Item $Stage -Recurse -Force }
if (Test-Path $Tarball) { Remove-Item $Tarball -Force }
New-Item -ItemType Directory -Path (Join-Path $Stage "web") -Force | Out-Null

Write-Host "==> [1/3] 构建前端 (Vite MPA) 与后端单 JAR"
& pwsh (Join-Path $Root "tools\build-all.ps1")
if ($LASTEXITCODE -ne 0) { throw "build-all.ps1 失败" }

Write-Host "==> [2/3] 组装离线安装包目录"
Copy-Item (Join-Path $Root "backend\target\hdqn-platform.jar") (Join-Path $Stage "hdqn-platform.jar") -Force
Copy-Item (Join-Path $Root "frontend\dist\*") (Join-Path $Stage "web") -Recurse -Force
Copy-Item (Join-Path $Root "deploy") (Join-Path $Stage "deploy") -Recurse -Force
Copy-Item (Join-Path $Root "install.sh") (Join-Path $Stage "install.sh") -Force
Copy-Item (Join-Path $Root "README.md") (Join-Path $Stage "README.md") -Force
Copy-Item (Join-Path $Root "docs") (Join-Path $Stage "docs") -Recurse -Force

# 清理本地开发残余 .env / backups / install.conf
Remove-Item (Join-Path $Stage "deploy\.env") -Force -ErrorAction SilentlyContinue
Remove-Item (Join-Path $Stage "deploy\install.conf") -Force -ErrorAction SilentlyContinue
Remove-Item (Join-Path $Stage "deploy\backups") -Recurse -Force -ErrorAction SilentlyContinue

# 统一确保脚本为 LF 换行
$shFiles = @(Get-Item (Join-Path $Stage "install.sh")) + @(Get-ChildItem (Join-Path $Stage "deploy\scripts") -Filter "*.sh")
foreach ($f in $shFiles) {
  $raw = [IO.File]::ReadAllText($f.FullName) -replace "`r`n", "`n"
  [IO.File]::WriteAllText($f.FullName, $raw, (New-Object System.Text.UTF8Encoding($false)))
}

$manifest = @{
  name = "hdqn-platform"
  version = $Version
  builtAt = (Get-Date).ToString("o")
  withDockerImages = $false
} | ConvertTo-Json
[IO.File]::WriteAllText((Join-Path $Stage "offline-manifest.json"), $manifest, (New-Object System.Text.UTF8Encoding($false)))

Write-Host "==> [3/3] 压缩生成 tar.gz"
tar -czf $Tarball -C $OutDir $StageName
if ($LASTEXITCODE -ne 0) { throw "tar 打包失败" }
Remove-Item $Stage -Recurse -Force

$sizeMb = [Math]::Round((Get-Item $Tarball).Length / 1MB, 2)
Write-Host "离线安装包已生成：$Tarball ($sizeMb MB)"
