# 易物圈 SwapLoop

SwapLoop 是校园闲置物品交换平台。发布物品时选择具体子类和估值，心愿可以选整个大类，也可以精确到子类。系统先找双人互换，再尝试三人循环，每位参与者的估值差上限为 10%。全员同意后生成订单，参与者可以约定交接地点与时间，分别确认收货。

## Docker 快速启动

在仓库根目录使用 Docker Desktop（Linux 容器）和 PowerShell 7。Compose 会在容器内构建 Vue 前端和 Spring Boot 后端，宿主机只需安装 Docker，无需另装 Node.js、Java 或 MySQL。

**已有旧数据库且还没升级到两级分类时，请先看下方的旧库升级步骤。** 新环境和已升级的环境可直接运行以下命令。首次构建需要联网获取基础镜像和依赖。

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

打开 [易物圈首页](http://127.0.0.1/)。首次空库会创建演示数据，可以注册账号，或使用下方演示账号。本地演示密码为 `SwapDemo2026!`，请勿将演示环境暴露到公网。

| 账号 | 昵称 | 初始物品 |
| --- | --- | --- |
| zhang01 | 小张 | 机械键盘 |
| li02 | 小李 | 蓝牙耳机 |
| wang03 | 小王 | 羽毛球拍 |
| chen04 | 小陈 | 暂无 |

前三件物品最初锁定在方案 101，物品大厅可能为空。登录后可在「我的方案」查看。方案过期后物品会释放。

### 服务与端口

| Compose 服务 | 用途 | 默认入口 |
| --- | --- | --- |
| frontend | Node 22 和 pnpm 构建，Nginx 提供静态文件及 API 代理 | [http://127.0.0.1/](http://127.0.0.1/) |
| backend | Spring Boot 处理账号、物品、匹配、订单和通知 | `http://127.0.0.1:8080/api` |
| db | MySQL 8.4 | 仅容器网络内的 `db:3306` |

前端通过同源 `/api/` 访问 `backend:8080`，支持直接打开或刷新 `/market`、`/plans`、`/orders` 和 `/decisions`。如果端口被占用，在根目录 `.env` 修改 `WEB_PORT` 或 `BACKEND_PORT`，再运行 `docker compose up -d --wait`。例如 `WEB_PORT=8088` 时访问 `http://127.0.0.1:8088/`。修改后端宿主机端口不影响容器内代理。

### 常用命令

| 操作 | 在仓库根目录执行 |
| --- | --- |
| 停止服务并保留容器和数据 | `docker compose stop` |
| 再次启动并等待健康检查 | `docker compose up -d --wait` |
| 修改前端后重新构建并启动 | `docker compose up -d --build --wait frontend` |
| 查看最近的日志 | `docker compose logs --tail 80 frontend backend db` |
| 前端本地热更新，只启动后端和数据库 | `docker compose up -d --build --wait backend`，再按[前端开发说明](frontend/README.md)启动 Vite |

数据库和图片分别保存在 `mysql_data` 和 `uploads` 卷。请保留 `.env`，已有库的密码不会随文件修改自动更新。**不要用 `docker compose down -v` 日常停机，该命令会删除项目数据卷。**

### Node 镜像下载受阻时

如果本机已有 Node.js 22、Corepack 和 Nginx 镜像，可在宿主机编译前端，再用同一份 Nginx 配置打包。以下命令从仓库根目录执行，适用于 PowerShell 7。已有当前版本的 `frontend/dist` 和后端镜像时，只需执行最后两行。

```powershell
docker compose build backend
Set-Location frontend
corepack pnpm@10.7.1 install --frozen-lockfile && corepack pnpm@10.7.1 build
Set-Location ..
docker build --target prebuilt -t swaploop-frontend:local ./frontend
docker compose up -d --no-build --wait
```

### 旧库升级

旧卷不会自动重放初始化脚本。先确认 `.env` 沿用原有凭据，启动数据库并等待 MySQL 可连接。缺少旧版表时健康检查可能暂时失败。

```powershell
docker compose up -d db
docker compose logs --tail 20 db
# 等待日志出现 ready for connections，再执行升级
./database/upgrade.ps1
docker compose up -d --build --wait
```

升级脚本先将数据库备份到 Git 忽略的 `database/backups/`，再补齐决策、资料、交接和通知表，执行[演示数据乱码修复](database/migrations/003_demo_utf8.sql)及[两级分类迁移](database/migrations/004_categories.sql)。8 个大类和 38 个子类保留了键盘、耳机、球拍的原编号。SQL 备份含用户数据和密码散列，请限制访问并另行备份图片卷。

## 开发文档

[后端开发计划](docs/后端开发计划.md) · [接口约定](docs/接口设计.md) · [数据模型](docs/数据库设计.md)

[后端审查与回归](docs/后端审查与回归.md) · [OpenAPI 导入文件](docs/openapi.json) · [UML 类图和时序图](docs/uml/README.md)

## 运行测试

**三容器联调**　在仓库根目录执行以下命令。测试会在随机端口创建独立项目，检查首页、前端路由和脚本资源，再经 Nginx 验证登录、图片上传、分类匹配、三人交换和重建后的数据持久化，最后清理临时容器及临时卷。

```powershell
docker compose build backend frontend
./backend/test-exchange.ps1 -WithFrontend
```

只验证后端时可以省略 `-WithFrontend`。前端单元测试见[前端说明](frontend/README.md)。

### 后端测试

使用 JDK 17。Windows PowerShell 在仓库根目录执行以下命令。首次使用 Wrapper 需要联网下载 Maven 和依赖，已有 Maven 3.9 可直接用 `mvn test`。

```powershell
Set-Location backend
.\mvnw.cmd test
```

默认测试从 backend 相对路径读取 SQL 和 docs/openapi.json，使用独立 H2 内存库和测试密钥。ApiTest 检查认证、物品、请求边界和文档路由。CycleMatcherTest 检查金额边界、物主排除、三人方向、替补和排序。MatchApiTest 检查方案、日志、事务和并发。ScanTest 主动模拟单个到期方案失败，验证后续任务继续运行。

Docker Desktop 启动后，在 backend 目录用 PowerShell 7 执行 `./test-mysql.ps1`。脚本创建临时 MySQL 8.4 容器，仅映射到本机随机端口，运行 MatchApiTest 后停止并移除容器。测试会建表并插入数据，MATCH_TEST_* 仅供测试脚本使用。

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

## 不使用 Docker 时的本机联调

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

## 历史验证记录

2026-12-23 使用 Docker Compose 5.5.1 和 MySQL 8.4.13 在临时项目中执行 `backend/test-exchange.ps1`。通过 HTTP 注册并登录四个账号，物品 14、15、16 形成方案 102，全员同意生成订单 1。非成员读取和收货均返回 403。前两人重复收货未多计，第三人确认后进度为 3/3、物品全部已交换。保留卷重建数据库和后端后，订单编号、完成时间和收货数保持一致。临时数据已清理，编号仅用于本次测试记录。

F09 的 HTTP 回归验证了超出 5 MiB 返回 413、伪造图片返回 415、非物主上传返回 403、旧版本上传返回 409。通过大厅查询封面地址，重建两项服务后下载图片，字节与原文件一致。

JDK 17、Maven 3.9.15 下执行 `mvn -o -B -ntp test`，26 项通过。其中 9 项在 Docker MySQL 8.4.13 上复测通过。完整结果见[审查与回归记录](docs/后端审查与回归.md)。测试报告由 Maven 写入 backend/target/surefire-reports。

## F14–F17 升级与联调

资料、线下安排和通知表由 Compose 在新库中自动初始化，已有库按上方旧库升级步骤处理。扩展接口见接口设计第 9 节。消息采用前端定时请求补齐及拉取，不需要额外消息服务。资料首版提供昵称和简介，未提供头像上传。线下安排确认不作为旧订单收货的强制门槛。

F14–F17 响应已统一为 camelCase、字符串 ID 与 UTC 日期。升级客户端时请按接口设计第 9 节调整字段名。扩展 UML 见图集 08–10。
