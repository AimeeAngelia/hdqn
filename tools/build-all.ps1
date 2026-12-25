$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot

Write-Host "==> 1/3 构建统一前端（门户 + 工作台 Vite MPA）"
Push-Location "$Root\frontend"
npm run typecheck
npm run lint
npm run build
Pop-Location

Write-Host "==> 2/3 同步前端产物至 Spring Boot static/"
$StaticDir = "$Root\backend\src\main\resources\static"
foreach ($item in @("app", "assets", "fonts", "index.html")) {
  $target = Join-Path $StaticDir $item
  if (Test-Path $target) { Remove-Item $target -Recurse -Force }
}
New-Item -ItemType Directory -Force -Path $StaticDir | Out-Null
Copy-Item "$Root\frontend\dist\*" "$StaticDir\" -Recurse -Force

Write-Host "==> 3/3 编译与打包后端（需要本机安装 JDK 17+，优先使用 Maven Wrapper）"
Push-Location "$Root\backend"
$MvnCmd = if (Test-Path ".\mvnw.cmd") { ".\mvnw.cmd" } else { "mvn" }
& $MvnCmd -B test
& $MvnCmd -B -DskipTests package
Pop-Location

Write-Host "完成：$Root\backend\target\hdqn-platform.jar"
