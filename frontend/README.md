# 易物圈前端

Vue 3 + TypeScript + Vite + Element Plus 的校园闲置交换客户端，固定使用 pnpm 10.7.1。账号和业务功能统一通过 SwapLoop 后端使用。打开网页即可登录或注册，验证通过后加载当前账号的数据。

## Docker 运行

在仓库根目录按[项目启动说明](../README.md)准备 `.env` 和数据库，运行 `docker compose up -d --build --wait`。默认打开 [http://127.0.0.1/](http://127.0.0.1/)，端口由 `WEB_PORT` 控制。Nginx 提供构建后的页面，并将 `/api/` 转发到 Compose 内的 `backend:8080`。修改前端源码后需重新构建镜像。

## 本地开发与热更新

```powershell
docker compose up -d --build --wait backend
Set-Location frontend
corepack pnpm@10.7.1 install --frozen-lockfile
corepack pnpm@10.7.1 test
corepack pnpm@10.7.1 dev
```

开发服务器显示 http://127.0.0.1:5173 后，可打开该地址。未登录时可从入口页注册或登录校园账号。Vite 将 `/api` 请求代理到 `127.0.0.1:8080`。生产静态构建使用 `corepack pnpm@10.7.1 build`，输出位于 `dist/`。

## 目录

- `src/views/` 保存大厅、我的方案、交换订单、决策记录四个用户页面。
- `src/components/` 保存复用的交换交接图、发布及查看物品表单、使用指引和状态确认弹窗。
- `src/stores/` 保存后端会话、服务端数据和当前账号在本机的个人列表整理设置。
- `src/domain/` 保存服务端对象和类别的映射。
- `src/api/client.ts` 约定 axios 基址为 `/api`，统一处理会话凭证。
- `docs/前端开发与后端联调说明.md` 说明前端与需求、权限、接口及验收编号的对应。

接口字段与示例见[接口设计](../docs/接口设计.md)和 [OpenAPI](../docs/openapi.json)。
