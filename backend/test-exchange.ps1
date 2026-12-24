#Requires -Version 7.0
# Full HTTP regression against a fresh Compose project. Requires the local backend image.
param([switch]$WithFrontend)
$ErrorActionPreference = 'Stop'
$project = 'swaploop-e2e-' + [guid]::NewGuid().ToString('N')
$oldPort = $env:BACKEND_PORT
$oldWebPort = $env:WEB_PORT
$oldSecrets = @{}
foreach ($key in 'MYSQL_PASSWORD','MYSQL_ROOT_PASSWORD','JWT_SECRET') {
    $oldSecrets[$key] = [Environment]::GetEnvironmentVariable($key)
}
$photo = Join-Path $PSScriptRoot "$project.png"

function Invoke-ProjectCompose {
    docker compose -p $project -f docker-compose.yml @args
    if ($LASTEXITCODE -ne 0) { throw "Compose failed for $project" }
}

function Start-TestExchange {
    if ($WithFrontend) {
        Invoke-ProjectCompose up -d --no-build --wait --wait-timeout 180 frontend
        $address = Invoke-ProjectCompose port frontend 80
        $homePage = Invoke-WebRequest -NoProxy -Uri "http://$address/"
        $route = Invoke-WebRequest -NoProxy -Uri "http://$address/plans"
        Assert-Exchange ($route.Content -eq $homePage.Content) 'SPA route fallback'
        $entry = [regex]::Match($homePage.Content, 'src="(/assets/[^"]+\.js)"').Groups[1].Value
        Assert-Exchange ($entry.Length -gt 0) 'bundled JavaScript reference'
        $bundle = Invoke-WebRequest -NoProxy -Uri "http://$address$entry"
        Assert-Exchange ($bundle.Headers['Content-Type'] -match 'javascript') 'JavaScript asset'
        Write-Output 'PASS frontend HTML, direct route and JavaScript'
    } else {
        Invoke-ProjectCompose up -d --no-build --wait --wait-timeout 180 backend
        $address = Invoke-ProjectCompose port backend 8080
    }
    $script:base = "http://$address/api"
}

function Assert-Exchange($condition, $description) {
    if (!$condition) { throw "Failed: $description" }
}

function Invoke-ExchangeApi($method, $path, $token, $payload = $null, $expected = 200) {
    $params = @{
        Uri = "$script:base/$path"
        Method = $method
        SkipHttpErrorCheck = $true
        NoProxy = $true
        TimeoutSec = 15
    }
    if ($token) { $params.Headers = @{ Authorization = "Bearer $token" } }
    if ($null -ne $payload) {
        $params.ContentType = 'application/json; charset=utf-8'
        $params.Body = $payload | ConvertTo-Json -Compress
    }
    $response = Invoke-WebRequest @params
    $result = $response.Content | ConvertFrom-Json
    Assert-Exchange ($response.StatusCode -eq $expected) "$method $path returned $($response.StatusCode) $($result.code)"
    if ($expected -lt 400) {
        Assert-Exchange ($result.code -eq 'OK') "$method $path response code"
        return $result.data
    }
}

function Wait-ExchangePlan($token) {
    for ($i=0; $i -lt 60; $i++) {
        $plans = Invoke-ExchangeApi GET 'matches?status=PENDING' $token
        if ($plans.total -eq 1) { return $plans.records[0] }
        Start-Sleep -Milliseconds 300
    }
    throw 'Timed out waiting for a new plan'
}

function Send-TestPhoto($id, $token, $version, $expected) {
    $response = Invoke-WebRequest -Uri "$script:base/items/$id/images" -Method Post -NoProxy -SkipHttpErrorCheck `
        -Headers @{Authorization="Bearer $token"} -Form @{file=(Get-Item -LiteralPath $photo);rowVersion="$version"}
    Assert-Exchange ($response.StatusCode -eq $expected) "upload expected $expected got $($response.StatusCode)"
    return ($response.Content | ConvertFrom-Json).data
}

function Assert-TestPhoto($path, $token, $expected) {
    $response = Invoke-WebRequest -NoProxy -Uri "$script:base$($path.Substring(4))" -Headers @{Authorization="Bearer $token"}
    Assert-Exchange ([Convert]::ToBase64String($response.Content) -eq $expected) 'stored photo matches upload'
}

Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    $env:BACKEND_PORT = '0'
    $env:WEB_PORT = '0'
    foreach ($key in $oldSecrets.Keys) {
        [Environment]::SetEnvironmentVariable($key, [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)), 'Process')
    }
    Start-TestExchange
    $demo = Invoke-ExchangeApi POST auth/login $null @{username='zhang01';password='SwapDemo2026!'}
    $seedPlan = Invoke-ExchangeApi GET 'matches/101' $demo.token
    $keyboard = $seedPlan.transfers | Where-Object itemId -eq '11'
    Assert-Exchange ($demo.user.nickname -ceq '小张' -and $keyboard.itemName -ceq '机械键盘' -and
        $keyboard.fromUser -ceq '小张' -and $keyboard.toUser -ceq '小王') 'UTF-8 demo login and transfers'
    Write-Output 'PASS UTF-8 demo login and transfers'
    $tokens = @()
    $items = @()
    $password = [guid]::NewGuid().ToString('N')
    foreach ($i in 0..3) {
        $name = "exchange$i"
        $null = Invoke-ExchangeApi POST auth/register $null @{username=$name;nickname="成员$i";password=$password} 201
        $login = Invoke-ExchangeApi POST auth/login $null @{username=$name;password=$password}
        $tokens += $login.token
    }
    $categories = Invoke-ExchangeApi GET categories $tokens[0]
    $digital = ($categories | Where-Object name -eq '数码电子').id
    $sports = ($categories | Where-Object name -eq '运动户外').id
    $basketball = ($categories | Where-Object name -eq '篮球').id
    Assert-Exchange ($categories.Count -eq 46 -and ($categories | Where-Object id -eq '1').parentId -eq $digital -and
        ($categories | Where-Object id -eq '3').parentId -eq $sports) 'legacy IDs and hierarchy'
    Invoke-ExchangeApi POST items $tokens[0] @{title='无效大类';categoryId=$digital;valueCents=50000;wishCategoryIds=@('1')} 400
    foreach ($i in 0..2) {
        $item = Invoke-ExchangeApi POST items $tokens[$i] @{
            title="交换物品$i";categoryId=[string]($i+1);valueCents=50000
            wishCategoryIds=@(if ($i -eq 1) { $sports; $basketball } else { [string](($i+1)%3+1) })
        } 201
        if ($i -eq 1) {
            Assert-Exchange ($item.wishCategoryIds.Count -eq 1 -and $item.wishCategoryIds[0] -eq $sports) 'group subsumes leaf'
            $broad = Invoke-ExchangeApi GET "items?categoryId=$digital" $tokens[0]
            $wanted = Invoke-ExchangeApi GET "items?categoryScope=wish&categoryId=$basketball" $tokens[0]
            $exact = Invoke-ExchangeApi GET 'items?categoryScope=wish&categoryId=1' $tokens[0]
            Assert-Exchange ($broad.total -eq 2 -and $wanted.total -eq 1 -and $exact.total -eq 0) 'item and wish scope'
            Write-Output 'PASS category hierarchy, exact and group filters'
        }
        $items += $item.id
    }
    $plan = Wait-ExchangePlan $tokens[0]
    Assert-Exchange ($plan.memberCount -eq 3 -and $plan.acceptedCount -eq 0) 'three waiting participants'
    foreach ($i in 0..2) {
        $transfer = $plan.transfers[$i]
        Assert-Exchange ($transfer.itemId -eq $items[$i] -and $transfer.toUser -eq "成员$(($i+2)%3)") 'delivery direction'
    }
    $reply = "matches/$($plan.id)/accept"
    Invoke-ExchangeApi POST $reply $tokens[0] @{userId='1'} 400
    Invoke-ExchangeApi GET "matches/0$($plan.id)" $tokens[0] $null 400
    Invoke-ExchangeApi DELETE "items/$($items[0])" $tokens[0] $null 405
    $before = Invoke-ExchangeApi GET "matches/$($plan.id)" $tokens[0]
    Assert-Exchange ($before.acceptedCount -eq 0) 'invalid reply cannot change the plan'
    Write-Output 'PASS canonical IDs, method errors and rejection of reply payloads'
    foreach ($i in 0..1) {
        $partial = Invoke-ExchangeApi POST $reply $tokens[$i]
        Assert-Exchange (!$partial.orderId -and $partial.acceptedCount -eq ($i+1)) 'partial acceptance'
    }
    $accepted = Invoke-ExchangeApi POST $reply $tokens[2]
    Assert-Exchange ($accepted.status -eq 'ACCEPTED' -and $accepted.orderId) 'order creation'
    $path = "orders/$($accepted.orderId)"
    $profile = Invoke-ExchangeApi PATCH profile $tokens[0] @{nickname='交接成员';bio='校园交换'}
    Assert-Exchange ($profile.id -is [string] -and $profile.bio -eq '校园交换') 'profile contract'
    $handoverPath = "$path/handover"
    Invoke-ExchangeApi GET $handoverPath $tokens[3] $null 403
    $empty = Invoke-ExchangeApi GET $handoverPath $tokens[0]
    Assert-Exchange ($empty.version -eq 0 -and $null -eq $empty.meetingAt -and !$empty.myAccepted) 'empty handover contract'
    $at = [DateTimeOffset]::UtcNow.AddHours(2).ToString('o')
    Invoke-ExchangeApi PUT $handoverPath $tokens[0] @{meetingAt=$at;place='图书馆'} 400
    $arrangement = Invoke-ExchangeApi PUT $handoverPath $tokens[0] @{version=0;meetingAt=$at;place='图书馆'}
    Assert-Exchange ($arrangement.version -eq 1 -and $arrangement.acceptedCount -eq 1) 'handover creation'
    Invoke-ExchangeApi PUT $handoverPath $tokens[1] @{version=0;meetingAt=$at;place='图书馆'} 409
    $null = Invoke-ExchangeApi POST "$handoverPath/accept" $tokens[1] @{version=1}
    $null = Invoke-ExchangeApi POST "$handoverPath/accept" $tokens[1] @{version=1}
    $confirmed = Invoke-ExchangeApi POST "$handoverPath/accept" $tokens[2] @{version=1}
    Assert-Exchange ($confirmed.acceptedCount -eq 3) 'handover all confirmed'
    $messages = Invoke-ExchangeApi GET notifications $tokens[0]
    $messageId = $messages.records[0].id
    Assert-Exchange ($messageId -is [string] -and $null -eq $messages.records[0].readAt) 'notification contract'
    Invoke-ExchangeApi POST "notifications/$messageId/read" $tokens[1] $null 404
    $null = Invoke-ExchangeApi POST "notifications/$messageId/read" $tokens[0]
    $null = Invoke-ExchangeApi POST "notifications/$messageId/read" $tokens[0]
    Write-Output 'PASS F14 F15 F17 handover versions, message ownership and profile'

    $repeat = Invoke-ExchangeApi POST $reply $tokens[2]
    Assert-Exchange ($repeat.orderId -eq $accepted.orderId) 'unique order'
    Invoke-ExchangeApi GET $path $tokens[3] $null 403
    Invoke-ExchangeApi POST "$path/receive" $tokens[3] $null 403
    $private = Invoke-ExchangeApi GET orders $tokens[3]
    Assert-Exchange ($private.total -eq 0) 'private order list'
    $pending = Invoke-ExchangeApi GET 'orders?status=PENDING_HANDOVER' $tokens[0]
    Assert-Exchange ($pending.total -eq 1 -and $pending.records[0].receivedCount -eq 0) 'pending order'
    foreach ($i in 0..1) {
        $receipt = Invoke-ExchangeApi POST "$path/receive" $tokens[$i]
        $same = Invoke-ExchangeApi POST "$path/receive" $tokens[$i]
        Assert-Exchange ($receipt.myReceived -and $same.receivedCount -eq ($i+1) -and !$same.completedAt) 'partial and repeated receipt'
        $locked = Invoke-ExchangeApi GET "items/$($items[$i])" $tokens[$i]
        Assert-Exchange ($locked.status -eq 'LOCKED') 'locked until last receipt'
    }
    $last = Invoke-ExchangeApi GET $path $tokens[2]
    Assert-Exchange (!$last.myReceived -and $last.receivedCount -eq 2) 'personal receipt status'
    $done = Invoke-ExchangeApi POST "$path/receive" $tokens[2]
    Assert-Exchange ($done.status -eq 'COMPLETED' -and $done.completedAt -and $done.receivedCount -eq 3) 'order completed'
    foreach ($i in 0..2) {
        $exchanged = Invoke-ExchangeApi GET "items/$($items[$i])" $tokens[$i]
        Assert-Exchange ($exchanged.status -eq 'EXCHANGED' -and $exchanged.rowVersion -eq 3) 'final item status'
    }
    $log = Invoke-ExchangeApi GET "agent/logs?planId=$($plan.id)&ruleCode=R09" $tokens[1]
    Assert-Exchange ($log.total -eq 3 -and $log.records[0].action -eq 'COMPLETE') 'R09 decision history'
    Write-Output "PASS plan=$($plan.id) order=$($done.id) items=$($items -join ',') receipts=3"
    $listing = Invoke-ExchangeApi POST items $tokens[0] @{
        title='图片样例';categoryId='1';valueCents=90000;wishCategoryIds=@('2')
    } 201
    $png = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII='
    [IO.File]::WriteAllBytes($photo, [byte[]]::new(5242881))
    Send-TestPhoto $listing.id $tokens[0] 1 413
    [IO.File]::WriteAllText($photo, 'invalid image')
    Send-TestPhoto $listing.id $tokens[0] 1 415
    [IO.File]::WriteAllBytes($photo, [Convert]::FromBase64String($png))
    Send-TestPhoto $listing.id $tokens[3] 1 403
    $updated = Send-TestPhoto $listing.id $tokens[0] 1 201
    Assert-Exchange ($updated.rowVersion -eq 2 -and $updated.imageUrls.Count -eq 1) 'photo row version'
    Send-TestPhoto $listing.id $tokens[0] 1 409
    $url = $updated.imageUrls[0]
    Assert-TestPhoto $url $tokens[1] $png
    $hall = Invoke-ExchangeApi GET items $tokens[1]
    Assert-Exchange ($hall.records[0].imageUrls[0] -eq $url) 'hall cover image'
    Write-Output 'PASS image upload, size, content, permissions, version and download'
    $two = Send-TestPhoto $listing.id $tokens[0] 2 201
    $imageIds = @($two.imageUrls | ForEach-Object { ($_ -split '/')[-1] })
    $reordered = Invoke-ExchangeApi PUT "items/$($listing.id)/images" $tokens[0] @{rowVersion=3;imageIds=@($imageIds[1],$imageIds[0])}
    Assert-Exchange ($reordered.imageUrls[0] -eq $two.imageUrls[1]) 'reordered cover'
    $removed = Invoke-ExchangeApi DELETE "items/$($listing.id)/images/$($imageIds[1])?rowVersion=4" $tokens[0]
    Assert-Exchange ($removed.imageUrls.Count -eq 1 -and $removed.rowVersion -eq 5) 'delete cover and compact'
    Invoke-ExchangeApi GET "items/$($listing.id)/images/$($imageIds[1])" $tokens[0] $null 404
    Write-Output 'PASS F16 cover sorting and deletion'

    $other = Invoke-ExchangeApi POST items $tokens[1] @{
        title='推荐测试';categoryId='2';valueCents=103500;wishCategoryIds=@($digital)
    } 201
    $suggest = "agent/recommendations?itemId=$($listing.id)"
    Invoke-ExchangeApi GET $suggest $tokens[3] $null 403
    Invoke-ExchangeApi GET 'agent/stats' $null $null 401
    $advice = Invoke-ExchangeApi GET $suggest $tokens[0]
    Assert-Exchange ($advice.reasonCode -eq 'PRICE_GAP' -and $advice.suggestions[0].candidateItemId -eq $other.id -and
        $advice.suggestions[0].suggestedValueCents -eq 93150) 'F12 exact suggested price'
    $original = Invoke-ExchangeApi GET "items/$($listing.id)" $tokens[0]
    Assert-Exchange ($original.rowVersion -eq 5 -and $original.valueCents -eq 90000) 'F12 advice is read only'
    $null = Invoke-ExchangeApi PATCH "items/$($listing.id)" $tokens[0] @{
        rowVersion=$original.rowVersion;valueCents=$advice.suggestions[0].suggestedValueCents
    }
    $pair = Wait-ExchangePlan $tokens[0]
    $decisionPath = "agent/logs?planId=$($pair.id)&ruleCode=R02"
    $logs = Invoke-ExchangeApi GET $decisionPath $tokens[0]
    $evidence = $logs.records[0].decision
    Assert-Exchange ($evidence.pairCount -eq 1 -and $null -eq $evidence.tripleCount -and
        $evidence.maxGapPct -eq 10 -and $evidence.eligible -eq 1) 'F11 actual pair search'
    Invoke-ExchangeApi GET $decisionPath $tokens[3] $null 403
    $stats = Invoke-ExchangeApi GET 'agent/stats' $tokens[2]
    Assert-Exchange ($stats.matchedItems -eq 8 -and $stats.coveragePct -eq 100 -and
        $stats.completedOrders -eq 1 -and $stats.pairPlans -eq 1 -and $stats.triplePlans -eq 2 -and
        $stats.daily.Count -eq 7 -and $stats.timedSearchCount -ge 2) 'F13 chart totals'
    Write-Output "PASS F11-F13 decisions=$($stats.decisionCount) matched=$($stats.matchedItems) completed=$($stats.completedOrders)"
    Invoke-ProjectCompose down
    Start-TestExchange
    Assert-TestPhoto $url $tokens[0] $png
    $reloaded = Invoke-ExchangeApi GET $decisionPath $tokens[1]
    Assert-Exchange ($reloaded.records[0].decision.searchMicros -eq $evidence.searchMicros -and
        $reloaded.records[0].decision.reasonCode -eq 'ONLY_CYCLE') 'F11 historical search evidence'
    Write-Output 'PASS photo persistence after recreating both services'
    $history = Invoke-ExchangeApi GET 'orders?status=COMPLETED' $tokens[0]
    $persistedMeeting = Invoke-ExchangeApi GET $handoverPath $tokens[0]
    Assert-Exchange ($persistedMeeting.version -eq 1 -and $persistedMeeting.acceptedCount -eq 3) 'handover persistence'
    $persistedProfile = Invoke-ExchangeApi GET profile $tokens[0]
    Assert-Exchange ($persistedProfile.bio -eq '校园交换' -and $persistedProfile.nickname -eq '交接成员') 'profile persistence'
    $persistedInbox = Invoke-ExchangeApi GET notifications $tokens[0]
    $savedMessage = @($persistedInbox.records | Where-Object { $_.id -eq $messageId })
    Assert-Exchange ($savedMessage.Count -eq 1 -and $null -ne $savedMessage[0].readAt) 'read notification persistence'
    Invoke-ExchangeApi GET "items/$($listing.id)/images/$($imageIds[1])" $tokens[0] $null 404
    Write-Output 'PASS F14-F17 persistence after container recreation'
    $again = Invoke-ExchangeApi POST "$path/receive" $tokens[0]
    Assert-Exchange ($history.total -eq 1 -and $history.records[0].id -eq $done.id -and
        $again.completedAt -eq $done.completedAt -and $again.receivedCount -eq 3) 'persistence and completed replay'
    Write-Output 'PASS persistence after recreating both services'

    $mouse = ($categories | Where-Object name -eq '鼠标').id
    $textbook = ($categories | Where-Object name -eq '教材').id
    $book = ($categories | Where-Object name -eq '课外书').id
    $study = ($categories | Where-Object name -eq '学习用品').id
    $a = Invoke-ExchangeApi POST items $tokens[2] @{
        title='无线鼠标';categoryId=$mouse;valueCents=6000;wishCategoryIds=@($textbook)
    } 201
    $b = Invoke-ExchangeApi POST items $tokens[3] @{
        title='校园小说';categoryId=$book;valueCents=6000;wishCategoryIds=@($digital)
    } 201
    $precise = Invoke-ExchangeApi GET "agent/recommendations?itemId=$($a.id)" $tokens[2]
    Assert-Exchange ($precise.filters.eligible -eq 0 -and $precise.suggestions[0].categoryId -eq $book) 'exact sibling excluded'
    $null = Invoke-ExchangeApi PATCH "items/$($a.id)" $tokens[2] @{
        rowVersion=$a.rowVersion;wishCategoryIds=@($study)
    }
    $groupPair = Wait-ExchangePlan $tokens[2]
    Assert-Exchange ($groupPair.memberCount -eq 2 -and $groupPair.transfers.itemId -contains $b.id) 'two group wishes'
    Write-Output 'PASS new leaf categories, precise sibling exclusion, recommendation and group matching'
} finally {
    try {
        if ($photo -and (Test-Path -LiteralPath $photo)) { Remove-Item -LiteralPath $photo }
        # Only this run's randomly named, disposable project owns these volumes.
        Invoke-ProjectCompose down --volumes
    } finally {
        $env:BACKEND_PORT = $oldPort
        $env:WEB_PORT = $oldWebPort
        foreach ($key in $oldSecrets.Keys) {
            [Environment]::SetEnvironmentVariable($key, $oldSecrets[$key], 'Process')
        }
        Pop-Location
    }
}
