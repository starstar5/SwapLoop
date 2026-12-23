# SwapLoop 提交与 PR 规范

前后端、数据库、Docker 配置和文档改动都走 Pull Request（PR）。一项任务开一个短分支，由另一位成员审查，获批后用 **Squash and merge** 合并。两人都不直接推送到 `main`。

## GitHub 规则与适用范围

仓库的 [rule-main](https://github.com/starstar5/SwapLoop/rules/30291400) 配置了以下要求。团队按这些要求执行。

- 合并前至少获得 1 个批准。推送修改代码的新提交后，旧批准失效，需要搭档重新审查。
- 合并前解决所有审查对话。对 GitHub 无法归属作者的改动，按页面提示补足额外批准。
- 只允许 Squash 合并。禁止删除受保护分支或向其强制推送。

**保护范围**　`rule-main` 已覆盖默认分支 `main`。调整分支设置后，可运行 `gh api repos/starstar5/SwapLoop/rules/branches/main` 核对生效规则。

## 分支与合并方向

| 仓库状态 | 从哪里建任务分支 | PR 目标 |
| --- | --- | --- |
| 只有 main | 最新 main | main |
| 已启用 develop 联调 | 最新 develop | develop，联调通过后再由 develop 提 PR 到 main |

提交前确认 PR 页面的 **base** 是目标分支，**compare** 是自己的任务分支。仅保护 main 时，develop 的互审由两人自行执行。合并后可以删除已合并的短分支，保留 main 和 develop。

分支名使用 `类型/任务编号-英文短名`，例如 `feat/f03-item-publish`、`fix/t05-expiry-race`。没有任务编号时可用 `docs/git-workflow` 或 `chore/docker-compose`。

## 提交信息

采用 `类型(范围): 中文动词短句`，范围可省略。PR 标题沿用同一格式，合并时用它作为最终提交标题。关联需求、规则或测试时，在标题末尾附上项目编号。

| 类型 | 用途 | 示例 |
| --- | --- | --- |
| feat | 新功能 | `feat(frontend): 增加物品发布表单 F03` |
| fix | 修复缺陷 | `fix(match): 阻止过期方案生成订单 T05` |
| test | 增补测试 | `test(agent): 覆盖双人匹配优先规则 R02` |
| docs | 文档 | `docs: 补充三人交换验收步骤` |
| refactor | 保持行为不变的重构 | `refactor(order): 提取收货状态判断逻辑` |
| chore | 构建和环境配置 | `chore(docker): 增加数据库健康检查` |

## 从开发到合并

以下以只有 main 时修改接口文档为例。在仓库根目录执行，先确认工作区干净。已启用 develop 时，将示例中的 main 换成 develop。

```powershell
git status --short
git switch main
git pull --ff-only origin main
git switch -c docs/f03-item-example
# 编辑并检查接口样例后，只暂存本次任务的文件
git add -- docs/接口设计.md
git diff --cached --check
git diff --cached
git commit -m "docs(api): 补充物品发布请求样例 F03"
git push -u origin docs/f03-item-example
```

1. **作者**在 GitHub 创建 PR，填写下方说明，邀请搭档审查。未完成时使用 Draft。
2. **搭档**核对改动范围和验证结果，发现问题时在对应代码行说明复现步骤，必要时选择 Request changes。
3. **作者**在原分支追加提交并执行 `git push`，原 PR 自动更新。逐条回复意见，搭档确认问题解决后重新 Approve。
4. **合并人**确认批准仍有效、讨论已解决、所需检查已通过，选择 Squash and merge。合并后从更新过的目标分支开始下一项任务。

## PR 说明模板

```markdown
### 改动与关联任务
对应的 F、R、T 编号或 Issue，改动前后的行为。

### 验证结果
列出运行命令或操作步骤、预期和实际结果。未验证项写明原因。

### 对搭档的影响
列出接口字段、数据库脚本、环境变量或部署步骤的变化。无影响时填无。
```

## 提交前检查

- **前端**附关键交互截图或复现步骤，说明使用模拟数据还是真实接口。依赖变化同时提交 `pnpm-lock.yaml`。
- **后端**记录相关测试结果。接口变化先更新[接口设计](./接口设计.md)，同步前端类型与模拟数据。数据库变更附初始化和增量脚本，说明已有数据如何升级。
- **Docker**按[开发规范](./技术选型与开发规范.md)运行 `docker compose config --quiet`，验证受影响服务能启动。变量变更同步更新 `.env.example`，只填写示例值。
- **文档**检查相对链接、命令和任务编号。仅修改文档时说明核对了哪些内容。
- **所有提交**检查暂存差异，排除真实密钥、令牌、`.env`、数据库卷、上传文件、`node_modules`、`dist` 和 `target`。
