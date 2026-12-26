#Requires -Version 7.0
# Back up the existing Compose database before applying repeatable migrations.
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    $null = New-Item -ItemType Directory -Force -Path database/backups
    $backup = 'database/backups/swaploop-' + (Get-Date -Format yyyyMMdd-HHmmss-fff) + '.sql'
    docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysqldump --single-transaction --no-tablespaces --set-gtid-purged=OFF -u"$MYSQL_USER" "$MYSQL_DATABASE"' > $backup
    if ($LASTEXITCODE -ne 0 -or !(Select-String -Path $backup -Pattern 'CREATE TABLE .*agent_log' -Quiet)) {
        throw "Backup failed. No migration applied."
    }
    Write-Output "Database backup: $backup"
    foreach ($migration in '001_agent_decision.sql','002_social.sql','003_demo_utf8.sql','004_categories.sql','005_notification_utf8.sql') {
        Get-Content -LiteralPath ("database/migrations/" + $migration) -Raw -Encoding utf8 |
            docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -u"$MYSQL_USER" "$MYSQL_DATABASE"'
        if ($LASTEXITCODE -ne 0) { throw 'Migration failed' }
    }
    docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" -e "SELECT COUNT(*) AS snapshots FROM agent_decision; SELECT COUNT(*) AS logs FROM agent_log;"'
    if ($LASTEXITCODE -ne 0) { throw 'Migration verification failed' }
} finally {
    Pop-Location
}
