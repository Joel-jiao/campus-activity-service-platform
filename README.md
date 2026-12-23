# 校园活动服务平台（campus-activity-service-platform）

面向高校的活动发布、报名、签到、评价、学分与通知一体化平台，包含 Spring Boot 后端与 uni-app（H5 + 微信小程序）前端。

## 技术栈

- 后端：JDK 1.8 · Spring Boot 2.7.2 · MyBatis-Plus 3.5.2 · MySQL 8 · Redis 5 · Knife4j（Swagger 2.0）· EasyExcel · 腾讯云 COS
- 前端：uni-app（Vue 3 + TypeScript + Vite），H5 与微信小程序双端共用代码

## 目录结构

```
src/                     后端源码（controller / service / mapper / model / job / aop / config）
src/test/                后端测试
src/main/resources/      配置（application*.yml）与 Mapper XML
sql/create_table.sql     表结构归档（禁止在共享/生产库直接执行）
caspUniapp/              前端 uni-app 工程（src/pages 学生端、src/pages-admin 发起人/管理端分包）
doc/                     阶段三件套（plan / task / build）与开发文档
plan.md                  项目总体方案与进度看板
target/                  构建产物与阶段取证（本地目录，不入库）
```

## 本地运行

后端（dev 默认端口 `8101`，context-path `/api`，依赖本机 MySQL 3306 与 Redis 6379）：

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
export CASP_DB_PASSWORD='<本机 MySQL 口令>'   # SEC-08：仓库不提供口令默认值；本地 dev/test 必须显式注入，建议使用强口令
./mvnw.cmd test
./mvnw.cmd package -DskipTests
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar
```

> SEC-08 本地安全口径：`application.yml` 不再包含数据库口令默认值（`CASP_DB_PASSWORD` 空默认）；未注入时应用虽可启动（Hikari 懒连接），但数据库请求会因 `Access denied` 返回 `50000`。本地 dev/test 等非 prod 配置仅允许连接本机数据库（`localhost`/`127.0.0.1`/`::1`，由 `NonProdDataSourceGuard` 启动期校验），禁止误连生产库；SQL 明文日志默认关闭（`NoLoggingImpl`），调试时请本地临时覆盖，禁止提交 SQL 日志配置。环境变量值不要写入仓库、日志或证据文件。

生产环境凭据均通过环境变量注入（数据库、Redis、COS、签到码密钥、Knife4j、微信小程序等），缺失时启动 fail-fast，详见 `target/fx-http/F6-release-checklist.md` 与 `plan.md`。

> 本地 Redis 只在仓库目录之外启动（例如工作目录 `C:\Users\joel\redis\bin`），并关闭 RDB 快照（`save ""`）；禁止在仓库根目录启动 Redis，避免 `dump.rdb` 落入版本库（SEC-03）。

前端（`caspUniapp/`）：

```bash
npm install
npm run dev:h5          # H5 开发
npm run dev:mp-weixin   # 微信小程序开发（需微信开发者工具）
npm run type-check
npm run build:h5
npm run build:mp-weixin
npm run gen:api         # 由后端 /api/v2/api-docs 重新生成接口类型
```

## 文档

- 总体方案与进度看板：[plan.md](plan.md)
- 前端开发文档（接口事实、鉴权、生成器、页面口径）：[doc/2026-12-18/前端开发文档.md](doc/2026-12-18/前端开发文档.md)
- 阶段交付记录：`doc/<yyyy-MM-dd>/`（命名 `<阶段>-<主题>-<HH-mm-ss>-{plan,task,build}.md`）
- 上线检查单与发布回滚记录：`target/fx-http/F6-release-checklist.md`、`target/fx-http/F6-release-rollback-record.md`

## 项目约束

- 零 DDL：表结构以 `sql/create_table.sql` 与真实库为准，禁止在共享/生产库执行建表脚本。
- 零物理删除：数据清理只走逻辑删除（`deleteTime`）。
- 凭据不入库：密钥、token、口令只通过环境变量注入，不写入仓库、日志或证据文件。
