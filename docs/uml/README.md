# 易物圈后端 UML 图集

[接口设计](../接口设计.md) · [数据库关系](../数据库设计.md) · [审查与回归](../后端审查与回归.md)

按主流程阅读第 3、4、6 图，拒绝与超时看第 5 图，图片管理看第 7 图。图中省略框架生成的代理、通用响应封装和部分查询细节。数据库箭头代表通过 Mapper 读写。

| 编号 | 主题 | 图形 | 可编辑源码 |
| --- | --- | --- | --- |
| 1 | 后端服务与数据访问 | [SVG](01-services.svg) | [PlantUML](01-services.puml) |
| 2 | 匹配算法与事务边界 | [SVG](02-matching.svg) | [PlantUML](02-matching.puml) |
| 3 | 发布与异步匹配 | [SVG](03-publish.svg) | [PlantUML](03-publish.puml) |
| 4 | 全员同意与建单 | [SVG](04-accept.svg) | [PlantUML](04-accept.puml) |
| 5 | 拒绝、超时与替补 | [SVG](05-rematch.svg) | [PlantUML](05-rematch.puml) |
| 6 | 确认收货与完成交换 | [SVG](06-receive.svg) | [PlantUML](06-receive.puml) |
| 7 | 图片写入、回滚和读取 | [SVG](07-upload.svg) | [PlantUML](07-upload.puml) |

## 1　后端服务与数据访问

控制器、业务服务、Mapper 和异步事件之间的依赖。账号认证由 Spring Security 过滤链统一执行。

![后端服务与数据访问](01-services.svg)

## 2　匹配算法与事务边界

CycleMatcher 按心愿方向找环，MatchPolicy 决定排序。交接清单使用相反的实物方向。F11 用 DecisionMapper 保存当时的依据，F12 的 RecommendationEngine 复用同一规则，F13 的 AnalyticsMapper 仅返回聚合数据。

![匹配算法与事务边界](02-matching.svg)

## 3　发布与异步匹配

I04 保存物品和心愿。事务提交后才处理事件，返回 201 时不保证已经生成方案。

![发布与异步匹配](03-publish.svg)

## 4　全员同意与建单

M03 在方案行锁内判断成员和回复。最后一人确认前复核物品锁，未到期才保存回复并建单。

![全员同意与建单](04-accept.svg)

## 5　拒绝、超时与替补

M04 和定时扫描共用释放事务。释放后原组合键仍生效，新方案不能继承原回复。

![拒绝、超时与替补](05-rematch.svg)

## 6　确认收货与完成交换

O03 只写当前成员首次收货时间。订单先锁行，再读计数，确保并发请求只完成一次。

![确认收货与完成交换](06-receive.svg)

## 7　图片写入、回滚和读取

I06、I07 共用物品的可见性规则。上传回滚时删除新增文件，读取时检查物品与图片的关联。

![图片写入、回滚和读取](07-upload.svg)

## 更新图形

使用 JDK 17 和 PlantUML 1.2025.4，在仓库根目录执行。将 jar 路径换成本机安装位置。图中文字使用微软雅黑。

```powershell
java -jar backend/target/plantuml.jar -charset UTF-8 -nometadata -tsvg "docs/uml/*.puml"
```

## F14–F17 扩展图

### 服务类图

[PlantUML 源码](08-social-classes.puml)

![服务类图](08-social-classes.svg)

### 交接安排与版本确认

[PlantUML 源码](09-handover.puml)

![交接安排与版本确认](09-handover.svg)

### 消息补齐与图片管理

[PlantUML 源码](10-inbox-images.puml)

![消息补齐与图片管理](10-inbox-images.svg)
