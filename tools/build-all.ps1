$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot

Write-Host "==> 1/3 构建统一前端"
Push-Location "$Root\frontend"
npm run typecheck
npm run lint
npm run build
Pop-Location

Write-Host "==> 2/3 同步门户与前端产物至 Spring Boot static/"
$StaticDir = "$Root\backend\src\main\resources\static"
if (Test-Path "$StaticDir\app") { Remove-Item "$StaticDir\app" -Recurse -Force }
if (Test-Path "$StaticDir\fonts") { Remove-Item "$StaticDir\fonts" -Recurse -Force }
if (Test-Path "$StaticDir\index.html") { Remove-Item "$StaticDir\index.html" -Force }
New-Item -ItemType Directory -Force -Path "$StaticDir\app" | Out-Null
Copy-Item "$Root\portal\*" "$StaticDir\" -Recurse -Force
Copy-Item "$Root\frontend\dist\*" "$StaticDir\app\" -Recurse -Force

Write-Host "==> 3/3 编译与打包后端（需要本机安装 JDK 17+ 与 Maven）"
Push-Location "$Root\backend"
mvn -B test
mvn -B -DskipTests package
Pop-Location

Write-Host "完成：$Root\backend\target\henu-youth-platform.jar"
