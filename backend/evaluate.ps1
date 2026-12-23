#Requires -Version 7.0
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    docker build --target evaluation -t swaploop-eval:local ./backend
    if ($LASTEXITCODE -ne 0) { throw 'Rule tests or image build failed' }
    $report = docker run --rm --network none --cpus 2 --memory 1g swaploop-eval:local
    if ($LASTEXITCODE -ne 0) { throw 'Evaluation failed' }
    $report | Set-Content -Encoding utf8NoBOM docs/匹配效果评估.md
    $report
} finally {
    Pop-Location
}
