# SEC-02 生产 Knife4j 启动期 fail-fast 修复（TD-F6-01）· 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-02 中优先级（发布前置）漏洞修复（v3.9.2 → v3.9.3） |
| 主题前缀 | `SEC-02-knife4j-guard-08-38-57`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-02 plan](./SEC-02-knife4j-guard-08-38-57-plan.md)（用户当轮明确指令继续修复 SEC-02，D-0～D-5 默认口径） |
| 出口 | G-SEC2-1～7（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，单测不触库、探针只读、测试通知逻辑清理扫残留；D-1 新增 `config/Knife4jProdGuardConfig.java`（`@Configuration` 构造器 `Environment` 校验，仅 prod 生效，不改 yml/pom）；D-2 prod 要求 `knife4j.basic.enable=true` 且解析后 username/password 非空且不含 `${`，中文报错不打印值；D-3 MockEnvironment 单测 7 用例 + 进程级 prod 4 负向 1 正向 + dev 冒烟，随机凭据仅进程 env 不落盘；D-4 漏洞清单 v1.2（SEC-02 关闭、FUNC-07 更新、统计 30→29）、根 plan v3.9.3（TD-F6-01 关闭）、前端开发文档 v1.2；D-5 范围仅后端守卫+测试+文档，不 commit。

---

## 0. 实施顺序

T1 新增守卫配置 → T2 新增 7 项单测 → T3 定向/全量测试与打包 → T4 进程级 prod 守卫矩阵（缺两变量/占位符/缺其一/basic=false/有效凭据 401-401-200）+ dev 冒烟 → T5 数据逻辑清理/Redis/停进程/凭据复扫 → T6 写 build/勾选 task/回写根 plan 与漏洞清单与前端开发文档

---

## 1. 任务清单（可勾选）

### T1 守卫配置

- [x] 新增 `src/main/java/com/yupi/springbootinit/config/Knife4jProdGuardConfig.java`：`@Configuration` 构造器注入 `Environment` 调用 `validate`；仅 active profiles 含 `prod` 生效；`knife4j.basic.enable` 非 true → 抛中文 `IllegalStateException`；解析后 `knife4j.basic.username`/`password` 为空或 trim 后含 `${` → 抛中文异常（消息含 `CASP_KNIFE4J_USERNAME/CASP_KNIFE4J_PASSWORD`，不打印值）
- [x] 中文 Javadoc 说明 SEC-02 / TD-F6-01、dev/test 不受影响、报错不输出凭据值

### T2 单测

- [x] 新增 `src/test/java/com/yupi/springbootinit/config/Knife4jProdGuardConfigTest.java`（纯 JUnit + `MockEnvironment`，7 用例）：prod 缺属性 / 空用户名 / 两个占位符 / 部分占位符 / basic 关闭 / 有效凭据通过 / dev+test 放行
- [x] 断言异常消息关键字与 `assertDoesNotThrow`，不写入任何真实凭据

### T3 自动化验证与打包

- [x] 定向：`./mvnw.cmd test -Dtest='Knife4jProdGuardConfigTest' > target/sec2-targeted-test.log 2>&1`，记录 Tests run/Failures/Errors/Skipped
- [x] 全量：`./mvnw.cmd test > target/sec2-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec2-package.log 2>&1`，记录 jar 字节/SHA256

### T4 进程级 prod 守卫矩阵与 dev 冒烟

- [x] `T-SEC2-01-prod-missing.txt`：prod profile + DB/COS/checkin 等其余守卫 env 满足、缺 `CASP_KNIFE4J_*` → rc=1、无 Started、命中守卫关键字、8101 空闲
- [x] `T-SEC2-02-prod-placeholder.txt`：`CASP_KNIFE4J_USERNAME`/`PASSWORD` 为占位符字面量（含 `${`）→ rc=1、命中守卫关键字
- [x] `T-SEC2-03-prod-partial.txt`：仅配其一（缺 password）→ rc=1、命中守卫关键字
- [x] `T-SEC2-04-prod-basic-off.txt`：`--knife4j.basic.enable=false` + 有效凭据 → rc=1、命中 basic 守卫关键字
- [x] `T-SEC2-05-prod-valid.txt`：prod + 随机强凭据 → Started；`/api/v2/api-docs` 无认证 401 / 错误 Basic 401 / 正确 Basic 200；`/api/doc.html` 无认证 401 / 正确 200（仅记录状态码）
- [x] `T-SEC2-06-dev-smoke.txt`：dev 默认 profile 启动成功，`GET /api/activityCategory/list` `code=0`
- [x] 记录各次探针日志到 `target/sec2-prod-*.log`/`sec2-dev-smoke.log`，确认 8101 无残留 LISTENING

### T5 清理与收尾

- [x] SQL 对账与逻辑清理：全量测试新增通知（主键区间 + 时间窗）先 SELECT 计数→`UPDATE ... SET deleteTime=NOW()`→残留 0；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；`operation_log` 只增）
- [x] Redis：确认 DB2/DB1 无本轮残留（仅按需 DEL 本轮键），MySQL/Redis 存活
- [x] 8101 无 LISTENING；自建 jar/临时进程全部停止
- [x] 删除 `target/sec2-tmp/` 临时脚本与含凭据文件，复扫标签/口令/token 字面值 0 命中

### T6 文档回写与汇报

- [x] 写同前缀 `SEC-02-knife4j-guard-08-38-57-build.md`（§0–§11、证据索引、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.3（表头/§2.2/§2.3/§2.4/§7/§8.1/§10/§11/§12 与关联文档）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.2：SEC-02 移入已修复、更新统计、FUNC-07 现状更新
- [x] 更新 `doc/2026-12-18/前端开发文档.md` §4.9/§13-2 与版本（v1.2）
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
