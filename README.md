# 易物圈 SwapLoop

[后端开发计划](docs/后端开发计划.md) · [接口约定](docs/接口设计.md) · [数据模型](docs/数据库设计.md)

[后端审查与回归](docs/后端审查与回归.md) · [OpenAPI 导入文件](docs/openapi.json) · [UML 类图和时序图](docs/uml/README.md)

已实现账号 A01–A03、类别与物品 I01–I05、图片上传与读取 I06–I07、自动匹配与方案 M01–M04、订单与收货 O01–O03、决策解释与统计 L01–L03 和 [F10 离线评估](docs/匹配效果评估.md)。Docker Compose 包含后端与 MySQL。前端容器尚未接入。

## Docker 启动

**已有数据卷请先运行升级脚本，补齐两级分类。** 新建环境直接执行下方启动步骤。已有库不会自动重放初始化脚本，先确保原来的 db 容器在运行。若已停止，可先执行 `docker compose up -d db` 并等待 MySQL 接受连接。此时缺少新表会导致健康检查暂时失败。

```powershell
./database/upgrade.ps1
docker compose up -d --build --wait
```

脚本在 database/backups 下创建独立 SQL 备份，再补齐决策快照和交接等表，并执行[演示数据中文修复](database/migrations/003_demo_utf8.sql)。修复只更新编号匹配且内容与已知乱码逐字节相同的演示昵称、类别、物品标题、方案快照和日志原因，可以重复执行。确认脚本打印 snapshots 和 logs 的数量后再启动新版服务。备份目录已被 Git 忽略，备份中含用户数据和密码散列，请限制访问。已有图片保存在 uploads 卷中，SQL 备份不含图片。

[分类迁移](database/migrations/004_categories.sql) 按名称补充 8 个大类和 38 个子类，保留键盘、耳机、球拍的原编号。重复执行不会重复插入。物品选择具体子类，心愿可选整类或多个子类。升级后刷新浏览器获取新字典。

### 新建环境

在仓库根目录使用 Docker Desktop 和 PowerShell 7。第一次部署到新环境时生成独立密码和签名密钥。已有 .env 会保留，若使用 .env.example 自行配置，请填完三个空值，JWT_SECRET 至少 32 字节。

```powershell
if (!(Test-Path .env)) {
    Get-Content .env.example | ForEach-Object {
        if ($_ -match '^(MYSQL_PASSWORD|MYSQL_ROOT_PASSWORD|JWT_SECRET)=$') {
            $_ + [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
        } else { $_ }
    } | Set-Content -Encoding utf8NoBOM .env
}
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
```

在 Docker Desktop 中查看项目 `swaploop`。后端默认地址为 `http://127.0.0.1:8080/api`，端口可用 BACKEND_PORT 修改。数据库仅通过内部网络 db:3306 访问。未登录请求 `GET /api/auth/me` 应返回 401。这里只提供 API，前端本地开发可通过 Vite 代理访问。

首次空卷启动自动执行建表和演示脚本。日常停机使用 `docker compose stop`，再次启动用 `docker compose start`。重建容器保留 mysql_data 和 uploads 卷。请保管本地 .env，修改其中的密码不会同步更改已有数据库账号。不要将演示环境直接暴露到公网。

## 运行测试

使用 JDK 17。Windows PowerShell 在仓库根目录执行以下命令。首次使用 Wrapper 需要联网下载 Maven 和依赖，已有 Maven 3.9 可直接用 `mvn test`。

```powershell
Set-Location backend
.\mvnw.cmd test
```

默认测试从 backend 相对路径读取 SQL 和 docs/openapi.json，使用独立 H2 内存库和测试密钥。ApiTest 检查认证、物品、请求边界和文档路由。CycleMatcherTest 检查金额边界、物主排除、三人方向、替补和排序。MatchApiTest 检查方案、日志、事务和并发。ScanTest 主动模拟单个到期方案失败，验证后续任务继续运行。

Docker Desktop 启动后，在 backend 目录用 PowerShell 7 执行 `./test-mysql.ps1`。脚本创建临时 MySQL 8.4 容器，仅映射到本机随机端口，运行 MatchApiTest 后停止并移除容器。测试会建表并插入数据，MATCH_TEST_* 仅供测试脚本使用。

完整 HTTP 回归在根目录先运行 `docker compose build backend`，再运行 `./backend/test-exchange.ps1`。脚本使用本地镜像新建随机项目、独立数据卷和随机端口。注册四个用户，三人发布并交换，第四人验证访问限制。脚本重建测试容器后检查订单和收货进度，最后仅清理该临时项目及其卷。

## F09 物品图片

物主可为 AVAILABLE 或 OFF_SHELF 的物品逐张上传 JPEG、PNG、WebP。每件最多五张，每张最多 5 MiB 和 2500 万像素。使用最新 rowVersion，上传成功后用响应中的新值继续上传。图片不改变匹配内容版本。以下 PowerShell 7 示例使用已登录的令牌和本人的物品编号。

```powershell
$base = 'http://127.0.0.1:8080'
$headers = @{Authorization="Bearer $token"}
$item = (Invoke-RestMethod "$base/api/items/$itemId" -Headers $headers).data
$form = @{file=(Get-Item -LiteralPath '.\photo.png');rowVersion="$($item.rowVersion)"}
$updated = (Invoke-RestMethod "$base/api/items/$itemId/images" -Method Post -Headers $headers -Form $form).data
$updated.imageUrls
```

列表和详情都返回有序 imageUrls。前端为空数组显示占位图，否则用带令牌的请求读第一张作为封面。下架、锁定、已交换物品的图片仅物主可读。返回 409 时检查错误码并刷新物品。容器内存储目录为 /app/uploads，使用独立卷。本地直接启动时默认为当前目录下的 uploads。备份时需同时保存数据库和图片卷。

## F10 离线评估

在仓库根目录用 PowerShell 7 运行 `./backend/evaluate.ps1`。脚本构建独立评估镜像并运行规则测试，再在断网容器中比较两种模式，结果写入 [匹配效果评估](docs/匹配效果评估.md)。输入是固定种子的模拟发布记录，不读写业务库。覆盖率表示进入方案的去重物品比例，计时范围为内存匹配过程。

## F11–F13 智能体联调

三个 GET 接口均需 Bearer 令牌，见[接口设计](docs/接口设计.md)第 6 节。原方案 101 是手工演示数据，没有实际搜索快照，使用新发布的物品验证解释。

1. 让两位不同用户分别发布 90000 分的键盘和 103500 分的耳机，心愿互选。使用没有其他相近物品的环境，等待日志出现 WAIT。
2. 键盘物主请求 `/api/agent/recommendations?itemId={键盘编号}`。在这组样本中，建议估值为 93150 分。建议不会写库，只在符合实际价值时由用户主动编辑。
3. 采纳后通过 `/api/agent/logs?planId={新方案编号}&ruleCode=R02` 检查 decision。pairCount 为 1，tripleCount 为 null，maxGapPct 为 10。可通过旧 WAIT 记录对比调整前后的依据。
4. 用 `/api/agent/stats` 读取图表数据。关注 coveragePct 和 orderCompletionPct 的不同含义。没有已建订单时，后者返回 null。

## 本机联调

1. 准备 MySQL 8.4 空库 swaploop 和仅有该库业务读写权限的 swaploop 用户。用有建表权限的账号在仓库根目录运行 `mysql --default-character-set=utf8mb4 -u root -p swaploop`，在客户端执行以下语句。

```sql
SET time_zone = '+00:00';
SOURCE database/schema.sql
SOURCE database/demo.sql
SOURCE database/migrations/001_agent_decision.sql
SOURCE database/migrations/002_social.sql
SOURCE database/migrations/004_categories.sql
```

脚本仅供空库首次执行。重复演示时可另建空库并设置 MYSQL_DATABASE。不要在已有业务库重放种子。演示账号 zhang01、li02、wang03、chen04 共用本地演示密码 `SwapDemo2026!`，仅限隔离开发环境。物品 11–13 已锁定在方案 101，初始大厅为空。小张登录后可用 `GET /api/items?scope=mine` 查看键盘。小陈可首先发布估值 10800 分、类别 3、心愿类别 1 的球拍。

2. 在 PowerShell 中进入 backend，设置当前会话环境变量后启动。应用默认连接 localhost 的 3306 端口，可用 MYSQL_HOST、MYSQL_PORT、MYSQL_DATABASE、MYSQL_USER 覆盖。根目录 .env.example 供后续 Compose 使用，直接运行 Spring Boot 时不会自动加载。

```powershell
$env:MYSQL_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host '数据库密码' -AsSecureString)).Password
$key = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($key)
$env:JWT_SECRET = [Convert]::ToBase64String($key)
.\mvnw.cmd spring-boot:run
```

3. 服务默认监听 8080。调用 `POST /api/auth/login` 后将响应中的 data.token 作为 Bearer 凭证。令牌有效期 7200 秒，重新生成签名密钥后旧令牌失效。

## 方案联调

1. 发布、实际修改在架内容或重新上架后，等待原事务提交再异步匹配。发布响应只代表保存成功。通过 `GET /api/matches?status=PENDING` 和 `GET /api/agent/logs?itemId=14` 刷新结果。
2. 在新初始化的演示库，用小陈发布上述球拍，小王调用 `POST /api/matches/101/reject`。用小张查询新方案，核对 11、12、14 成组，旧方案保留小李原来的回复。交接方向用 `GET /api/matches/{id}` 的 transfers 查看。
3. 小张、小李、小陈分别调用 `POST /api/matches/{id}/accept`。最后一次同意返回 orderId。重复提交同一回复返回当前状态，反悔返回 409。过期时服务端先释放再返回 PLAN_EXPIRED。
4. 用 `GET /api/orders?status=PENDING_HANDOVER&page=1&size=20` 查看本人的待交接订单，用 `GET /api/orders/{orderId}` 查看进度。通过返回的 planId 获取方案交接清单。
5. 各成员用自己的令牌调用 `POST /api/orders/{orderId}/receive`，不传请求体。重复确认不改变首次收货时间。最后一人确认后，订单变为 COMPLETED，物品全部变为 EXCHANGED，原物主保留。
6. 通过 `GET /api/agent/logs?planId=101` 检查拒绝记录，使用新方案 ID 和 ruleCode=R09 查看收货记录。方案日志仅成员可读，无方案的等待记录仅物主可读。

默认方案有效期 86400 秒，扫描间隔 30000 毫秒。可用 Spring Boot 参数 `--swaploop.plan-ttl-seconds=60 --swaploop.scan-ms=5000` 缩短演示周期。有效期设置只影响新建方案，演示方案 101 的截止时间由种子 SQL 写入。

## 本轮验证

2026-12-23 使用 Docker Compose 5.5.1 和 MySQL 8.4.13 在临时项目中执行 `backend/test-exchange.ps1`。通过 HTTP 注册并登录四个账号，物品 14、15、16 形成方案 102，全员同意生成订单 1。非成员读取和收货均返回 403。前两人重复收货未多计，第三人确认后进度为 3/3、物品全部已交换。保留卷重建数据库和后端后，订单编号、完成时间和收货数保持一致。临时数据已清理，编号仅用于本次测试记录。

F09 的 HTTP 回归验证了超出 5 MiB 返回 413、伪造图片返回 415、非物主上传返回 403、旧版本上传返回 409。通过大厅查询封面地址，重建两项服务后下载图片，字节与原文件一致。

JDK 17、Maven 3.9.15 下执行 `mvn -o -B -ntp test`，26 项通过。其中 9 项在 Docker MySQL 8.4.13 上复测通过。完整结果见[审查与回归记录](docs/后端审查与回归.md)。测试报告由 Maven 写入 backend/target/surefire-reports。

## F14–F17 升级与联调

新增资料、线下安排和通知表，已有库先备份，再执行 database/migrations/002_social.sql，新环境由 Compose 自动初始化。扩展接口见接口设计第 9 节。消息采用前端定时请求补齐及拉取，不需要额外消息服务。资料首版提供昵称和简介，未提供头像上传。线下安排确认不作为旧订单收货的强制门槛。

F14–F17 响应已统一为 camelCase、字符串 ID 与 UTC 日期。升级客户端时请按接口设计第 9 节调整字段名。扩展 UML 见图集 08–10。
