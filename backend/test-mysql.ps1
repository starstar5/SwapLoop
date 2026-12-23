# Run only the match integration tests in a disposable MySQL 8.4 container.
$ErrorActionPreference = 'Stop'
$name = 'swaploop-test-' + [guid]::NewGuid().ToString('N')
$keys = 'MYSQL_ROOT_PASSWORD','MYSQL_PASSWORD','MATCH_TEST_URL','MATCH_TEST_USER','MATCH_TEST_PASSWORD'
$old = @{}
foreach ($key in $keys) { $old[$key] = [Environment]::GetEnvironmentVariable($key) }
Push-Location $PSScriptRoot
try {
    $env:MYSQL_ROOT_PASSWORD = [guid]::NewGuid().ToString('N')
    $env:MYSQL_PASSWORD = [guid]::NewGuid().ToString('N')
    $container = docker run --rm -d --name $name -p 127.0.0.1::3306 -e MYSQL_ROOT_PASSWORD -e MYSQL_PASSWORD -e MYSQL_USER=swaploop -e MYSQL_DATABASE=matches_test mysql:8.4
    if ($LASTEXITCODE -ne 0) { throw 'Failed to start MySQL' }
    $port = (docker port $name 3306).Split(':')[-1]
    $env:MATCH_TEST_URL = "jdbc:mysql://127.0.0.1:${port}/matches_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&allowPublicKeyRetrieval=true&useSSL=false"
    $env:MATCH_TEST_USER = 'swaploop'
    $env:MATCH_TEST_PASSWORD = $env:MYSQL_PASSWORD
    $deadline = (Get-Date).AddSeconds(120)
    do {
        Start-Sleep -Seconds 2
        docker exec $name sh -c 'MYSQL_PWD=$MYSQL_PASSWORD mysql -h127.0.0.1 -uswaploop matches_test -e "SELECT VERSION()" 2>/dev/null'
        if ($LASTEXITCODE -eq 0) { break }
        if ((Get-Date) -gt $deadline) { throw 'MySQL startup timeout' }
    } while ($true)
    if (Get-Command mvn.cmd -ErrorAction SilentlyContinue) {
        mvn.cmd -B -ntp test "-Dtest=MatchApiTest"
    } else {
        .\mvnw.cmd -B -ntp test "-Dtest=MatchApiTest"
    }
    if ($LASTEXITCODE -ne 0) { throw 'MatchApiTest failed' }
} finally {
    foreach ($key in $keys) { [Environment]::SetEnvironmentVariable($key, $old[$key], 'Process') }
    if ($container) { docker stop $container | Out-Null }
    Pop-Location
}
