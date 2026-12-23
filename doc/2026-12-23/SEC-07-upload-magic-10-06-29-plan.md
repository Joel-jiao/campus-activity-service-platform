# SEC-07 上传文件头魔数校验（JPEG/PNG/WebP 内容与后缀一致性）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-07 低优先级漏洞加固**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.9 → **v3.9.10**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-07-upload-magic-10-06-29`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 10-06-29 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `de0e5e8` + SEC-05/SEC-06 未提交修复；后端全量测试 126（125 执行 + 1 既有 skip）；MySQL/Redis 存活（Redis `save ""`、DB1/DB2=0）；8101 空闲 |
| 出口门禁 | **G-SEC7-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + 文件头魔数校验 + 测试更新/新增 + 定向/全量测试/打包 + HTTP 取证 + 漏洞清单/根 plan/前端开发文档回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-07 · P0 上传基线见 [P0 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/P0-defects-22-15-22-build.md) |

---

## 0. 提请评审的决策点（用户已明确指令修复 SEC-07，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库与隔离 | 全量 `mvn test` 固定新增约 120 条通知（既有 DV-F6-02）；HTTP 上传取证需登录临时用户；本轮无 DDL/业务表写入 | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；HTTP 临时用户前缀 `sec7` + 时间戳，注册后仅登录/上传（合法魔数走校验后因无 COS 凭据返回 `50000`，不上传成功），结束精确 id `UPDATE user SET deleteTime=NOW()` 并扫残留；临时 token/idx 经 logout 或 DEL 清理；测试通知按主键区间 + 时间窗逻辑删除并扫残留；保护账号 id=1/2/4/5 |
| D-1 | 魔数规则 | 现状 [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java#L119-L132) 仅校验非空/大小/后缀白名单（jpeg/jpg/png/webp），伪造后缀的文本/任意字节可进入 COS；P0 已随机文件名、禁 svg；上传上限头像 1MB、封面/评价 5MB | 后缀白名单校验后校验文件头（最多读取前 12 字节，不整文件缓冲）：`jpeg`/`jpg` → `FF D8 FF`；`png` → `89 50 4E 47 0D 0A 1A 0A`；`webp` → 字节 0–3 为 `RIFF` 且 8–11 为 `WEBP`（容器头，不限制 VP8/VP8L/VP8X 子类型）；文件过短/内容不匹配 → `BusinessException(PARAMS_ERROR(40000), "文件内容与后缀不匹配")`；流读取异常 → `PARAMS_ERROR "文件读取失败"`；校验顺序保持 biz→非空→大小→后缀→魔数（登录前，匿名非法仍 40000） |
| D-2 | 既有测试与新增测试 | `FileControllerValidationTest` 现有 11 个用例用全 0 字节 `MockMultipartFile`，新增魔数校验后合法用例会被拒 | 更新测试辅助 `mockFile` 按后缀写入对应合法魔数头（jpg/jpeg → FF D8 FF；png → 8 字节 PNG 签名；webp → RIFF+WEBP；其他后缀保持全 0 供后缀拒绝用例）；保留原 11 个大小/后缀/空文件/归一化断言；新增 6 用例（JPEG/jpeg 别名、PNG、WebP 合法；PNG 头配 jpg 后缀拒绝；文本伪造 .jpg 拒绝；截断 WebP 拒绝）→ 该类 17 用例 |
| D-3 | HTTP 取证 | `/api/file/upload` 需登录 + multipart；COS 无真实凭据，合法文件在校验通过后返回 `50000 "上传失败"`（P0 基线口径） | dev jar 8101 + 临时用户登录（token 仅内存）；Python 手工构造 multipart 上传：① 合法 PNG 头 `.png`（头像 ≤1MB）→ `50000`（证明魔数通过，进入 COS 失败）；② 合法 WebP 头 `.webp`（评价）→ `50000`；③ 文本字节伪造 `.jpg` → `40000 "文件内容与后缀不匹配"`；④ PNG 头 + `.jpg` 后缀 → `40000`；⑤ 截断 WebP（`RIFF` 不足 12 字节）→ `40000`；⑥ 匿名合法 PNG → `40100`；结果保存 `target/sec7-http/T-SEC7-01..06.json` + `run-summary.txt` |
| D-4 | 文档回写与范围 | 漏洞清单 v1.8（SEC-07 低）、根 plan v3.9.9、前端文档 v1.5；前端上传白名单已为 jpeg/jpg/png/webp（P0 去 svg），无需改 | 漏洞清单 v1.9：SEC-07 移入已修复、§2 删除、统计 25→24（低 12→11）、§6 下一项 SEC-08、§7 附录；根 plan v3.9.10（表头/当前阶段/关联文档/§2.2-16/§2.3/§2.4/§7/§10/§11/§12）；前端开发文档 v1.6（§8 上传补魔数校验说明、§13 补 SEC-07）；前端零改动；不 commit（SEC-05/06/07 改动保留工作区） |
| D-5 | 范围边界 | — | 不做图片解码/压缩/内容审核/COS 侧权限（外部运维项）；不改头像/封面/评价大小上限与后缀集合；不改前端；不引入新依赖；不 `mvn clean`；不 commit |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 上传文件在服务端通过后缀白名单后进一步校验真实文件头魔数，拒绝“伪造扩展名”的非图片内容进入临时文件与 COS。
2. 保持合法 JPEG/PNG/WebP 上传路径及既有大小/后缀/空文件规则不变；兼容大小写后缀。
3. 补齐单测、HTTP 证据与文档回写。

### 1.2 G-SEC7 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC7-1 | 合法魔数：JPEG/JPG（FF D8 FF）、PNG（8 字节签名）、WebP（RIFF+WEBP）通过 `validFile`；既有 11 个大小/后缀/空文件用例仍通过 | `FileControllerValidationTest` 旧 11 + 新 6（合法组）全绿 |
| G-SEC7-2 | 伪造拒绝：文本字节 `.jpg`、PNG 头 `.jpg` 后缀、截断 WebP（<12/无 WEBP）均 `40000 "文件内容与后缀不匹配"`；后缀非法（svg/gif）仍 `40000 "文件类型错误"`；空/超限规则优先 | 新增 3 个拒绝用例 + 原 svg/gif/空/超限用例 |
| G-SEC7-3 | HTTP：合法 PNG `.png` / 合法 WebP `.webp` 通过魔数后因无 COS 凭据返回 `50000 "上传失败"`；伪造 `.jpg`、PNG 头 `.jpg`、截断 WebP 返回 `40000 "文件内容与后缀不匹配"`；匿名合法 PNG 返回 `40100` | `target/sec7-http/T-SEC7-01..06.json` + `run-summary.txt` |
| G-SEC7-4 | 回归：定向 17/17；全量 0 Fail/0 Err（132=131+1 既有 skip）；package 成功；dev jar 冷启动 | `target/sec7-targeted-test.log`、`sec7-full-test.log`、`sec7-package.log`、`sec7-app.log` |
| G-SEC7-5 | 清洁与回写：临时用户/测试通知/Redis key 清理残留 0；DB 回基线；8101 释放；MySQL/Redis 存活；漏洞清单 v1.9、根 plan v3.9.10、前端开发文档 v1.6；未 commit | SQL 对账、`redis-cli`、`netstat`、文档链接 |

### 1.3 不在本轮范围

- 不处理 SEC-08/SEC-09、BUS/FUNC；不做图片深度解码/EXIF 清理/压缩/内容审核；不改上传大小上限与后缀集合；不改 COS 配置/上传返回结构；不改前端/`pom.xml`/`application*.yml`/`sql/*`。
- 不 `mvn clean`、不停止 MySQL/Redis、不 commit。

---

## 2. 现状核对结论（2026-12-23 10:06 实测）

- Git：HEAD `de0e5e8`，工作区含 SEC-05/SEC-06 未提交改动；本轮在其上修改。
- [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java#L40-L143)：biz 枚举校验（3 类）→ `validFile`（非空、头像 1MB/其余 5MB、后缀白名单 `jpeg/jpg/png/webp` 小写比较）→ `getLoginUser` → 临时文件固定前缀 `casp-upload-` → 随机 8 位文件名 → `cosManager.putObject` → 返回 `cosHost + filepath`；无文件内容校验。
- [FileControllerValidationTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/controller/FileControllerValidationTest.java)：11 个纯 JUnit 用例，`mockFile` 生成全 0 字节并按大小构造；未覆盖魔数。
- P0 证据口径（`target/p0-http/T-C01-upload.txt`）：合法文件通过校验后因 COS 未配置返回 `50000 "上传失败"`；非法后缀/大小/空文件 `40000`；匿名合法 `40100`（上传路径本次保持不变）。
- 前端：`mine` 头像与活动封面上传白名单 `jpeg/jpg/png/webp`（P0 去 svg），无需改动。
- 环境：MySQL 3306、Redis 6379 存活（`save ""`、DB1/DB2=0）；8101 空闲；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1056`。

---

## 3. 技术方案

### 3.1 魔数规则（D-1）

| 后缀（小写） | 文件头要求（读取前 12 字节内） |
| --- | --- |
| `jpg` / `jpeg` | 字节 0–2 = `FF D8 FF` |
| `png` | 字节 0–7 = `89 50 4E 47 0D 0A 1A 0A` |
| `webp` | 字节 0–3 = `RIFF`，字节 8–11 = `WEBP`（不限制 `VP8 `/`VP8L`/`VP8X` 子类型） |

- `validFile` 在 `ALLOWED_IMAGE_SUFFIXES.contains(suffix)` 之后读取文件头：最多读取 12 字节（循环 `InputStream.read` 直至 12 字节或 EOF），不整文件缓冲。
- 辅助方法 `static boolean matchesImageMagic(String suffix, byte[] header, int length)` 包级可见，便于纯单测覆盖；`readHeader(MultipartFile)` 读取前 12 字节（`IOException` → `40000 "文件读取失败"`）。
- 不匹配/读取字节不足要求 → `BusinessException(ErrorCode.PARAMS_ERROR, "文件内容与后缀不匹配")`（40000）。
- 校验顺序：biz → 非空 → 大小 → 后缀 → 魔数 → 登录（保持 P0 口径：匿名合法内容 `40100`，匿名非法内容 `40000`）。

### 3.2 测试（D-2）

- 更新 `FileControllerValidationTest.mockFile(originalFilename, size)`：按 `resolveSuffix` 填充合法魔数头（`jpg/jpeg` FF D8 FF；`png` 8 字节 PNG 签名；`webp` RIFF+4 字节零+WEBP；其他后缀保持全 0），保留原 11 用例的语义与断言。
- 新增 6 用例：
  1. `magic_acceptsJpegAndJpgAlias`：`.jpg` 与 `.jpeg` + FF D8 FF 均通过；
  2. `magic_acceptsPng`：`.png` + PNG 签名通过；
  3. `magic_acceptsWebp`：`.webp` + `RIFF....WEBP` 通过；
  4. `magic_rejectsPngHeaderWithJpgSuffix`：PNG 头配 `.jpg` → 40000「文件内容与后缀不匹配」；
  5. `magic_rejectsTextSpoofedAsJpg`：文本 `"not an image"` 配 `.jpg` → 40000；
  6. `magic_rejectsTruncatedWebp`：`RIFF` + 少量字节（<12 或缺少 WEBP）配 `.webp` → 40000。
- 另可加 `matchesImageMagic` 直接单位断言（长度 2/7/11 边界）——按需并入上述拒绝用例。

### 3.3 HTTP 取证（D-3）

- 启动 dev jar 8101；注册临时用户 `sec7u<ts>` 登录（token 仅内存、不落盘）、不依赖 COS 凭据。
- 手工构造 multipart（字段 `file` + `biz`，body 含文件名/Content-Type/内容字节）：
  1. `T-SEC7-01-valid-png.json`：PNG 签名 + `.png` + `biz=user_avatar`（≤1MB，登录）→ `50000 "上传失败"`；
  2. `T-SEC7-02-valid-webp.json`：`RIFF\0\0\0\0WEBP` + `.webp` + `biz=activity_feedback`（登录）→ `50000`；
  3. `T-SEC7-03-spoofed-jpg.json`：文本 `not an image` + `.jpg`（登录）→ `40000 "文件内容与后缀不匹配"`；
  4. `T-SEC7-04-mismatch.json`：PNG 签名 + `.jpg`（登录）→ `40000`；
  5. `T-SEC7-05-truncated-webp.json`：`RIFF` 4 字节 + `.webp`（登录）→ `40000`；
  6. `T-SEC7-06-anon-valid-png.json`：合法 PNG 不带头 → `40100`。
- 结果保存 `target/sec7-http/`，`run-summary.txt` 汇总；结束后 logout/清 token、临时用户逻辑删除、停 jar。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java) | 新增魔数常量/匹配方法/文件头读取；`validFile` 后缀校验后追加魔数校验；中文注释/Javadoc |
| [FileControllerValidationTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/controller/FileControllerValidationTest.java) | 更新 `mockFile` 按后缀写入合法魔数；保留原 11 用例；新增 6 魔数用例 |
| `doc/2026-12-23/SEC-07-upload-magic-10-06-29-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` / `doc/2026-12-18/前端开发文档.md` | 文档回写 |

不改：前端/`pom.xml`/`application*.yml`/`sql/*`、其他 Controller/Service、上传大小/后缀集合/错误码/返回结构。

---

## 5. 数据与 SQL 口径

- 单测纯 JUnit，不启动 Spring、不访问 DB/Redis、不写文件。
- HTTP 阶段临时用户：`sec7u<ts>` 注册（`operation_log` +1）、登录（+1）、上传失败被切面记录与否按现状（上传无 `@OperationLog`）、logout（+1）；清理按精确 id `UPDATE user SET deleteTime=NOW()`，扫 `sec7%` 未删除=0；不产生业务数据/COS 对象（合法魔数也因无凭据在 `putObject` 前失败，无临时文件残留由 `finally` 清理）。
- Redis：仅清理临时 token/idx 键（DB2），DB1 不动；不 `FLUSHDB`、不停止 MySQL/Redis。
- 全量测试通知增量：按主键区间 + 时间窗逻辑删除并扫残留为 0；`operation_log` 只增。

---

## 6. 测试与取证计划

- 定向：`./mvnw.cmd test -Dtest='FileControllerValidationTest'`（`target/sec7-targeted-test.log`），预期 17/17。
- 全量：`./mvnw.cmd test`（`target/sec7-full-test.log`），预期 `Tests run: 132, Failures: 0, Errors: 0, Skipped: 1`（126 + 6）。
- 打包：`./mvnw.cmd package -DskipTests`（`target/sec7-package.log`）。
- HTTP：`target/sec7-http/T-SEC7-01..06.json` + `run-summary.txt`。
- 独立验算：单测断言异常码/消息与通过场景；HTTP 脚本断言上传响应码/消息；SQL 对账与残留扫描。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| 既有单测夹具 | 原测试用全 0 字节，新增魔数校验会拒绝；需更新 `mockFile` 写入合法头 | 已同步更新辅助方法；重跑定向/全量验证；不改变原断言口径 |
| 合法文件兼容性 | 真实 JPEG/PNG/WebP 均满足对应魔数（含 EXIF 的 JPEG 仍以 FF D8 FF 开头；WebP 容器固定 RIFF....WEBP）；大小写后缀已归一 | 真实 COS 正向仍受 EXT-F6-08 边界（无真实凭据），本地以 50000 证明通过校验；如需放宽某格式另评审 |
| WebP 子类型 | 仅校验 RIFF+WEBP 容器头，不限制 VP8/VP8L/VP8X | 与后缀白名单一致；后续如需严格子类型可扩展 |
| 读取流异常 | `getInputStream` 失败抛 `40000 "文件读取失败"`，不会放行 | MockMultipartFile 与真实 multipart 均支持；异常兜底明确 |
| 测试副作用 | 全量通知 + HTTP 临时用户/审计只增 | 按 D-0 逻辑删除并扫残留；不改保护账号 1/2/4/5 |

---

## 8. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='FileControllerValidationTest' > target/sec7-targeted-test.log 2>&1
./mvnw.cmd test > target/sec7-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec7-package.log 2>&1
# dev jar 8101 + HTTP multipart 取证（合法 PNG/WebP 50000、伪造 40000、匿名 40100）→ target/sec7-http/
# SQL 逻辑清理临时用户/测试通知、Redis 清理 token、停 jar、netstat 8101 释放、文档回写
```

---

## 9. 交接

- 下一代码项：**SEC-08**（默认开发配置口令/SQL 日志收敛）→ **SEC-09**（手机号落库/频控）；发布前置 FUNC-01～10 另行推进。
- 本轮三件套：`./SEC-07-upload-magic-10-06-29-plan.md` / `-task.md` / `-build.md`。
