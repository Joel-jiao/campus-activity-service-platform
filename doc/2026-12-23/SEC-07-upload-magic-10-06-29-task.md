# SEC-07 上传文件头魔数校验（JPEG/PNG/WebP 内容与后缀一致性）· 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-07 低优先级漏洞加固（v3.9.9 → v3.9.10） |
| 主题前缀 | `SEC-07-upload-magic-10-06-29`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-07 plan](./SEC-07-upload-magic-10-06-29-plan.md)（用户当轮明确指令修复 SEC-07，D-0～D-5 默认口径） |
| 出口 | G-SEC7-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，单测纯 JUnit 不写库，HTTP 夹具 `sec7` 前缀+时间戳逻辑清理扫残留，通知区间+时间窗清理扫残留；D-1 魔数规则 JPEG/JPG `FF D8 FF`、PNG `89 50 4E 47 0D 0A 1A 0A`、WebP `RIFF`(0–3)+`WEBP`(8–11)，最多读前 12 字节，不匹配/字节不足 `40000 "文件内容与后缀不匹配"`，流异常 `40000 "文件读取失败"`，校验顺序 biz→非空→大小→后缀→魔数→登录；D-2 更新 `FileControllerValidationTest.mockFile` 按后缀写合法魔数，保留原 11 用例并新增 6 魔数用例（总 17）；D-3 HTTP 6 用例（合法 PNG/WebP→50000、伪造/错配/截断→40000、匿名合法→40100），token 仅内存；D-4 文档回写漏洞清单 v1.9（SEC-07 关闭、统计 25→24〔低 12→11〕、下一项 SEC-08）、根 plan v3.9.10、前端开发文档 v1.6；前端零改动；不 commit。

---

## 0. 实施顺序

T1 `FileController` 魔数校验 → T2 更新/新增 `FileControllerValidationTest` → T3 定向/全量测试与打包 → T4 dev jar 启动 + HTTP multipart 取证 6 用例 → T5 数据逻辑清理/Redis/停 jar/凭据复扫 → T6 写 build/勾选 task/回写根 plan 与漏洞清单与前端开发文档

---

## 1. 任务清单（可勾选）

### T1 `FileController` 魔数校验

- [x] `src/main/java/com/yupi/springbootinit/controller/FileController.java`：新增魔数常量（JPEG/PNG/WebP 字节数组或判定）、`static boolean matchesImageMagic(String suffix, byte[] header, int length)`（包级可见）、`readHeader(MultipartFile)` 读取前 12 字节（`IOException` → `40000 "文件读取失败"`）
- [x] `validFile` 在 `ALLOWED_IMAGE_SUFFIXES` 校验后读取文件头并校验；不匹配/字节不足抛 `BusinessException(PARAMS_ERROR, "文件内容与后缀不匹配")`；保留原大小/空文件/后缀顺序与消息；更新中文 Javadoc

### T2 测试更新与新增

- [x] `FileControllerValidationTest.mockFile` 按后缀填充合法魔数（jpg/jpeg FF D8 FF；png 8 字节签名；webp RIFF+4 零+WEBP；其他后缀全 0），保留原 11 用例断言不变
- [x] 新增 6 用例：`.jpg`/`.jpeg` 合法 JPEG；PNG 合法；WebP 合法；PNG 头配 `.jpg` 拒绝；文本伪造 `.jpg` 拒绝；截断 WebP 拒绝（均断言码 40000 与消息）

### T3 自动化验证与打包

- [x] 定向：`./mvnw.cmd test -Dtest='FileControllerValidationTest' > target/sec7-targeted-test.log 2>&1`，预期 17/17
- [x] 全量：`./mvnw.cmd test > target/sec7-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`），预期 132
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec7-package.log 2>&1`，记录 jar 字节/SHA256

### T4 HTTP 取证（dev jar，8101）

- [x] 启动 dev jar（`target/sec7-app.log`），等待 Started，确认 8101 LISTENING
- [x] 注册临时用户 `sec7u<ts>` 并登录（token 仅内存，不打印/不落盘）
- [x] `T-SEC7-01-valid-png.json`：PNG 签名 `.png` + `biz=user_avatar` → `50000 "上传失败"`
- [x] `T-SEC7-02-valid-webp.json`：`RIFF....WEBP` `.webp` + `biz=activity_feedback` → `50000`
- [x] `T-SEC7-03-spoofed-jpg.json`：文本 `not an image` `.jpg` → `40000 "文件内容与后缀不匹配"`
- [x] `T-SEC7-04-mismatch.json`：PNG 签名 `.jpg` → `40000`
- [x] `T-SEC7-05-truncated-webp.json`：`RIFF` 4 字节 `.webp` → `40000`
- [x] `T-SEC7-06-anon-valid-png.json`：匿名合法 PNG → `40100`
- [x] `run-summary.txt` 汇总（不保存 token）

### T5 清理与收尾

- [x] SQL 逻辑清理临时用户（精确 id `UPDATE user SET deleteTime=NOW()`，`sec7%` 残留 0）
- [x] 全量测试新增通知按主键区间 + 时间窗逻辑删除（先 SELECT 计数→UPDATE→残留 0），记录 `notification` 前后与 `operation_log` 只增
- [x] Redis：清理临时 token/idx 键（或 logout 已吊销后复核），确认 DB2/DB1=0；MySQL/Redis 存活
- [x] StopCommand 停 jar；`netstat` 确认 8101 无 LISTENING；无残留 `casp-upload-*` 临时文件
- [x] 删除 `target/sec7-tmp/` 临时脚本/夹具，复扫证据无 token/口令字面值

### T6 文档回写与汇报

- [x] 写同前缀 `SEC-07-upload-magic-10-06-29-build.md`（§0–§11、证据索引、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.10（表头/当前阶段/关联文档/§2.2-16/§2.3/§2.4/§7/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.9：SEC-07 移入已修复、§2 删除、统计 25→24（低 12→11）、§6 下一项 SEC-08、§7 附录
- [x] 更新 `doc/2026-12-18/前端开发文档.md` 至 v1.6：§8 上传补魔数校验说明、§13 补 SEC-07 项
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
