# SEC-07 上传文件头魔数校验（JPEG/PNG/WebP 内容与后缀一致性）· 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-07 低优先级漏洞加固（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.9 → **v3.9.10**） |
| 主题前缀 | `SEC-07-upload-magic-10-06-29`（plan / task / build 共用） |
| 完成时间 | 2026-12-23 10-06-29 起 |
| 改动面 | `FileController.java` + `FileControllerValidationTest.java`；文档 3 处回写；前端/配置/pom/sql 零改动 |
| 入口基线 | HEAD `de0e5e8` + SEC-05/SEC-06 未提交修复（保留）；本轮新增 SEC-07 改动未 commit |
| 上游 | [SEC-07 plan](./SEC-07-upload-magic-10-06-29-plan.md) · [SEC-07 task](./SEC-07-upload-magic-10-06-29-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-07 |

---

## 0. 结论速览（G-SEC7 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC7-1 | 合法魔数 JPEG/JPG、PNG、WebP 通过；原 11 个大小/后缀/空文件用例保持 | **达成** | `FileControllerValidationTest` 17/17（旧 11 + 新 6：合法 JPEG/JPG、PNG、WebP） |
| G-SEC7-2 | 文本字节 `.jpg`、PNG 头 `.jpg` 后缀、截断 WebP、`.webp` 容器错误均 `40000 "文件内容与后缀不匹配"`；svg/gif/空/超限规则保持 | **达成** | 新增 3 个拒绝用例（含截断与错容器 WebP）+ 原 svg/gif/空/超限用例 |
| G-SEC7-3 | HTTP：合法 PNG/WebP 通过校验后因无 COS 凭据 `50000 "上传失败"`；伪造/错配/截断 `40000`；匿名合法 `40100` | **达成** | `target/sec7-http/` 7 文件：[T-SEC7-01-valid-png.json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-01-valid-png.json)、[T-SEC7-02-valid-webp.json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-02-valid-webp.json)、[T-SEC7-03-spoofed-jpg.json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-03-spoofed-jpg.json)、[T-SEC7-04-mismatch.json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-04-mismatch.json)、[T-SEC7-05-truncated-webp.json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-05-truncated-webp.json)、[T-SEC7-06-anon-valid-png.json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-06-anon-valid-png.json)、[run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec7-http/run-summary.txt)（6/6 PASS） |
| G-SEC7-4 | 定向 17/17；全量 0 Fail/0 Err（132=131+1 既有 skip）；package；dev jar 冷启动 | **达成** | [sec7-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/sec7-targeted-test.log)、[sec7-full-test.log](file:///d:/Code/campus-activity-service-platform/target/sec7-full-test.log)、[sec7-package.log](file:///d:/Code/campus-activity-service-platform/target/sec7-package.log)、[sec7-app.log](file:///d:/Code/campus-activity-service-platform/target/sec7-app.log)（Started 8.895s；仅 2 次合法上传预期 COS 失败 ERROR 日志 4 行） |
| G-SEC7-5 | 清洁与回写：临时用户/测试通知/Redis/临时文件清理残留 0；DB 回基线；8101 释放；MySQL/Redis 存活；文档回写；未 commit | **达成** | §6/§7/§8 |

**一句话结论**：`/file/upload` 在既有 biz/大小/后缀校验后新增文件头魔数校验（JPEG `FF D8 FF`、PNG 8 字节签名、WebP `RIFF....WEBP`），伪造扩展名/错配/截断文件均 `40000`；合法文件仍走原上传链（无 COS 凭据时 `50000`），单测 17/17、HTTP 6/6、全量 132 全绿。

---

## 1. 交付物清单

| 文件 | 变更 |
| --- | --- |
| [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java#L55-L223) | 新增 `HEADER_LENGTH=12`、`JPEG_MAGIC`、`PNG_MAGIC`；新增 `readHeader(MultipartFile, byte[])`（最多 12 字节，`IOException` → `40000 "文件读取失败"`）、`matchesImageMagic(suffix, header, length)`（包级可见）与 `prefixMatches`；`validFile` 后缀白名单后校验魔数，不匹配/字节不足 → `40000 "文件内容与后缀不匹配"`；校验顺序保持 biz→非空→大小→后缀→魔数→登录 |
| [FileControllerValidationTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/controller/FileControllerValidationTest.java) | `mockFile` 按后缀写入合法魔数头（其他后缀全 0），原 11 用例断言不变；新增 6 用例：`magic_acceptsJpegAndJpgAlias`、`magic_acceptsPng`、`magic_acceptsWebp`、`magic_rejectsPngHeaderWithJpgSuffix`、`magic_rejectsTextSpoofedAsJpg`、`magic_rejectsTruncatedWebp`（含错误容器 `AVIF` 断言） |
| [SEC-07 plan](./SEC-07-upload-magic-10-06-29-plan.md) / [SEC-07 task](./SEC-07-upload-magic-10-06-29-task.md) / 本文件 | 三件套 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.9 → **v3.9.10**（表头、当前阶段、关联文档、§2.2-16、§2.3、§2.4、§7、§10、§11、§12） |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | v1.9：SEC-07 移入已修复、§2 删除、统计 25→24（低 12→11）、§6 下一项改 SEC-08、§7 附录 |
| [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | v1.6：§8 上传补魔数校验说明 + §13 补 SEC-07 项 |

不改：前端/`pom.xml`/`application*.yml`/`sql/*`、上传大小上限/后缀集合/错误码/返回结构、其他 Controller/Service。

---

## 2. 构建与自动化测试

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 定向测试 | `./mvnw.cmd test -Dtest='FileControllerValidationTest'` | `Tests run: 17, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS` |
| 全量测试 | `./mvnw.cmd test` | `Tests run: 132, Failures: 0, Errors: 0, Skipped: 1`（Skipped 为既有 `CosManagerTest`），`BUILD SUCCESS`；基线 126 + 新增 6 = 132 |
| 打包 | `./mvnw.cmd package -DskipTests` | `BUILD SUCCESS`；jar 134,067,242 B；SHA256 `3d644767256840001736389af307729b31cbb8c51f7331eb09ad7fb506d2c0a9` |

未执行 `mvn clean`（保护 `target/` 证据目录）。

---

## 3. 取证环境与夹具

- dev profile，8101；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar --server.port=8101`；`Started MainApplication in 8.895 seconds`；日志 ERROR 4 行为 2 次合法文件上传（PNG/WebP）在无 COS 凭据时 `DefaultCosHttpClient` 失败 + `FileController` 记录上传失败（预期路径，见 T-SEC7-01/02）。
- 轮前基线：`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification（未删除）=426（物理 3211）/ operation_log=1056`；Redis DB2=0、DB1=0；8101 空闲。
- HTTP 临时用户：`sec7u991883` → id 3981，登录取 token 仅脚本内存（未打印/未落盘），结束后 logout；脚本与夹具位于 `target/sec7-tmp/`，取证后已删除；无遗留 `casp-upload-*` 临时文件（临时目录计数 0）。

---

## 4. T-SEC7 HTTP 取证结果（6/6 PASS）

原始响应位于 `target/sec7-http/`（6 JSON + [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec7-http/run-summary.txt)）。

| 用例 | 上传内容 | 响应 | 断言 | 证据 |
| --- | --- | --- | --- | --- |
| T-SEC7-01 | PNG 签名 + `.png`，`biz=user_avatar`（登录） | `50000`「上传失败」 | 魔数通过，进入 COS 失败（无凭据） | [json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-01-valid-png.json) |
| T-SEC7-02 | `RIFF\0\0\0\0WEBP` + `.webp`，`biz=activity_feedback`（登录） | `50000`「上传失败」 | 魔数通过，进入 COS 失败 | [json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-02-valid-webp.json) |
| T-SEC7-03 | 文本 `not an image` + `.jpg`（登录） | `40000`「文件内容与后缀不匹配」 | 伪造扩展名拒绝 | [json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-03-spoofed-jpg.json) |
| T-SEC7-04 | PNG 签名 + `.jpg`（登录） | `40000`「文件内容与后缀不匹配」 | 内容与后缀错配拒绝 | [json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-04-mismatch.json) |
| T-SEC7-05 | `RIFF` 4 字节 + `.webp`（登录） | `40000`「文件内容与后缀不匹配」 | 截断 WebP 拒绝 | [json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-05-truncated-webp.json) |
| T-SEC7-06 | PNG 签名 + `.png`，无 token | `40100` | 合法文件校验通过后登录拦截 | [json](file:///d:/Code/campus-activity-service-platform/target/sec7-http/T-SEC7-06-anon-valid-png.json) |

---

## 5. 独立验算

1. **纯单测枚举魔数**：`FileControllerValidationTest` 通过 `MockMultipartFile` 构造合法/伪造/截断/错容器字节，直接断言 `validFile` 的异常码与消息；`readHeader` 最多读 12 字节，不依赖文件大小。
2. **原 P0 用例兼容**：辅助 `mockFile` 按后缀写入合法魔数，原 11 个大小/后缀/svg/gif/空文件/后缀归一用例保持原断言全部通过。
3. **HTTP multipart 实测**：Python 手工构造 multipart（字段 `file` + `biz`）逐一验证 6 种内容；合法 PNG/WebP 进入 COS 上传失败（`50000`），其余均为 `40000`；匿名合法为 `40100`；仅保存响应 JSON，无 token 字面值。
4. **SQL 对账**：见 §6，清理后临时用户与通知区间残留 0。

---

## 6. 一致性与 SQL 对账

| 时点 | `user`（未删除） | `notification` 物理 / 未删除 | `operation_log` | Redis DB2 / DB1 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 轮前基线 | 4 | 3211 / 426 | 1056 | 0 / 0 | 入口状态（SEC-05/06 未提交代码，DB 未变） |
| 定向测试后 | 4 | 3211 / 426 | 1056 | 0 / 0 | 纯单测不写库 |
| 全量测试后 | 4 | 3357 / 546 | 1065 | 0 / 0 | 新增通知 id 3212–3357（146 物理 / 120 未删除）；日志 +9 只增 |
| HTTP 取证后 | 5（3981） | 3357 / 546 | 1068 | 0 / 0 | +3 审计（注册/登录/登出；上传无 `@OperationLog`）；logout 已吊销 token |
| 清理后终态 | **4** | 3357 / **426** | 1068（只增，保留） | **0 / 0** | 临时用户 1 行逻辑删除；通知区间 120 行逻辑删除；Redis 0/0 |

其他表终态：`activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0`；`sec7%` 未删除用户 0；8101 无 LISTENING；MySQL 3306 / Redis 6379 存活；`/c/Users/joel/AppData/Local/Temp/casp-upload-*` 0 个。

---

## 7. 数据清理记录

| 对象 | 清理前 | 操作 | 影响行数 | 残留扫描 |
| --- | --- | --- | --- | --- |
| HTTP 临时用户 id 3981（`sec7u991883`） | 1 未删除 | `UPDATE user SET deleteTime=NOW() WHERE id IN (3981) AND deleteTime IS NULL` | 1 | `userAccount LIKE 'sec7%' AND deleteTime IS NULL` = **0**；未删除用户=4 |
| 全量测试新增通知 id 3212–3357（createTime 10:07–10:12 窗口） | 未删除 120（物理 146） | `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN 3212 AND 3357 AND deleteTime IS NULL AND createTime BETWEEN '2026-12-23 10:07:00' AND '2026-12-23 10:12:00'` | 120 | 区间 `deleteTime IS NULL` = **0**；未删除通知=426 |
| Redis 临时键 | 0（logout 已清 token/idx） | `DEL casp:wx:sess:idx:3981`（防御性） | 0 | `DBSIZE` DB2=0、DB1=0 |
| 临时脚本/夹具 | `target/sec7-tmp/run_sec7_http.py`、`fixtures.json` | DeleteFile + rmdir | 2 | `target/sec7-tmp` 不存在 |
| jar 进程 | 1（PID 2432，8101） | StopCommand | 1 | `netstat` 8101 无 LISTENING；MySQL/Redis 存活 |

物理行均保留（逻辑删除）；未执行 `DELETE/TRUNCATE`/DDL，未执行 `sql/create_table.sql`；`signup/checkin/credit/feedback` 保持 0；合法上传的临时文件由 `finally` 清理，无残留。

---

## 8. 合规检索与文档回写

- 未改前端、`pom.xml`、`application*.yml`、`sql/*`、`ErrorCode`、上传大小/后缀集合/返回结构。
- 证据无 token/口令：`target/sec7-http/` 仅保存上传响应 JSON 与断言汇总；脚本与夹具已删除；临时用户已逻辑删除。
- 未执行 `git commit`（用户未要求）；工作区含 SEC-05 + SEC-06 + SEC-07 未提交改动。
- 文档回写：
  - 漏洞清单 v1.8→**v1.9**：SEC-07 从 §2 移入 §1 已修复，§2 删除；统计未关闭 **25→24**（高 0 / 中 3 / 低 **12→11** / 发布前置 10）；§6 下一代码项改 **SEC-08**；§7 附录补 SEC-07 证据。
  - 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.9→**v3.9.10**：表头、当前阶段、关联文档、§2.2-16、§2.3、§2.4 SEC-07 终态、§7 风险行、§10 看板、§11 第 18 条、§12 变更记录。
  - 《前端开发文档》v1.5→**v1.6**：§8 上传口径补魔数校验（JPEG `FF D8 FF`、PNG 签名、WebP `RIFF....WEBP`；不匹配 `40000`「文件内容与后缀不匹配」）；§13 补 SEC-07 条目（前端零改动）。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处置与回归 |
| --- | --- | --- | --- |
| — | 本轮无实现/口径偏差；定向 17/17、全量 132 全绿；2 次合法上传的 COS ERROR 日志为无凭据预期行为（T-SEC7-01/02） | — | — |

**边界**：

1. **仅魔数头校验**：非深度解码/EXIF 清理/压缩/内容审核；精心构造的“带合法头 + 恶意负载”图片仍可能通过（超出本轮，见 SEC-07 建议“必要时接图片压缩/内容审核”）。
2. **WebP 仅查容器头** `RIFF....WEBP`，不限制 `VP8 `/`VP8L`/`VP8X` 子类型；与后缀白名单一致。
3. **合法上传正向仍受 EXT-F6-08**：无真实 COS 凭据，本地以 `50000 "上传失败"` 证明通过校验进入 COS 调用；真实凭据注入后需复验 URL 可达（既有发布前置）。
4. **`/file/upload` 无审计**（既有 P0 口径未变），失败/成功日志沿用现状。

---

## 10. 对下一阶段交接

- **已完成**：SEC-01～SEC-07 关闭；P0 级已收口并推送；SEC-05/SEC-06/SEC-07 改动未 commit。
- **下一代码项**：漏洞清单 §2 **SEC-08**（默认开发配置弱口令与 SQL 明文日志收敛）→ **SEC-09**（手机号落库/频控）；发布前置 FUNC-01～10 另行推进。
- **环境终态**：分支 `feature/p0-baseline` HEAD `de0e5e8`（与 `origin/feature/p0-baseline` 同步）；工作区含 SEC-05/06/07 未提交改动；8101 空闲；MySQL 3306 / Redis 6379 存活（Redis `save ""`、DB1/DB2=0）；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1068`（只增）。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-23/SEC-07-upload-magic-10-06-29-{plan,task,build}.md` |
| 自动化日志 | `target/sec7-targeted-test.log`、`target/sec7-full-test.log`、`target/sec7-package.log` |
| 启动日志 | `target/sec7-app.log` |
| HTTP 取证 | `target/sec7-http/T-SEC7-01-valid-png.json`、`T-SEC7-02-valid-webp.json`、`T-SEC7-03-spoofed-jpg.json`、`T-SEC7-04-mismatch.json`、`T-SEC7-05-truncated-webp.json`、`T-SEC7-06-anon-valid-png.json`、`run-summary.txt` |
| 源码/单测 | `src/main/java/com/yupi/springbootinit/controller/FileController.java`；`src/test/java/com/yupi/springbootinit/controller/FileControllerValidationTest.java` |
