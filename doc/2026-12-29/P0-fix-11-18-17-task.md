# P0 上线阻塞项修复 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | P0-fix-11-18-17 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./P0-fix-11-18-17-plan.md) |

---

## T0 基线确认

- [ ] 核对当前工作区未提交改动与 HEAD 中 wx-login/App/auth 版本
- [ ] 确认 `npm run test` 当前 23/33（auth.spec 10 失败）

## T1 P0-03 恢复微信登录 + 强制绑定学号

- [ ] 恢复 `caspUniapp/src/pages/wx-login/index.vue` 为生产版绑定页（学号+密码，无调试输出）
- [ ] 更新 `caspUniapp/src/App.vue`：小程序静默 `wx.login` → `needBind=true` 强制 `reLaunch('/pages/wx-login/index')`
- [ ] 更新 `caspUniapp/src/utils/auth.ts`：恢复 `wxEntry` 与 40330/40331/40337 分支；`requireLogin` 增加 `needBind` 拦截跳绑定页
- [ ] `caspUniapp/src/pages.json` 恢复 `pages/wx-login/index` 注册
- [ ] `caspUniapp/src/pages/login/index.vue`：移除调试 `code/message` 输出；小程序端增加「微信登录」按钮
- [ ] `caspUniapp/tests/unit/auth.spec.ts`：恢复后 33/33；补充 `needBind` 拦截用例

## T2 P0-01 构建时注入 API 地址

- [ ] 新增 `caspUniapp/scripts/build.mjs`（校验并注入 `VITE_API_BASE_URL_H5` / `VITE_API_BASE_URL_MP`，临时 `.env.production.local` 构建后恢复）
- [ ] `caspUniapp/package.json` `build:h5`/`build:mp-weixin` 改走脚本
- [ ] `.env.production` 去占位改为说明；新增 `.env.production.example`
- [ ] 验证：无 env 构建 fail-fast；注入 env 后双端构建成功且产物含注入地址
- [ ] 更新 `README.md` 构建说明

## T3 P0-02/P0-04/P0-05/P0-06/P0-07 本地收口与文档同步

- [ ] 更新 `doc/release/release-checklist.md`：基线（20 页/前端测试）、前端构建注入说明、§3 增加账号口令处置步骤、FUNC-01/FUNC-08 口径
- [ ] 更新 `当前项目漏洞或缺陷.md` FUNC-01 现状描述
- [ ] 核对小程序构建产物 `project.config.json` appid 与 `manifest.json` 一致
- [ ] 输出外部执行清单（生产 env/COS/DB 补丁/真机）于 build 文档

## T4 验证

- [ ] `npm run test` 全绿
- [ ] `npm run type-check` EXIT=0
- [ ] 注入 env 后 `npm run build:h5`、`npm run build:mp-weixin` EXIT=0
- [ ] 未注入 env 时 `npm run build:h5` 非 0 退出且提示清晰
- [ ] `git status` 核对无敏感文件/无无关改动

## T5 提交与 tag

- [ ] 分组提交全部改动（含既有 UI 改动、本轮修复、文档）
- [ ] 打 tag `v1.0.0-rc1`
- [ ] 不 push（用户未要求）

## T6 文档回写

- [ ] 新增 `doc/2026-12-29/P0-fix-11-18-17-build.md`（改动清单/验证结果/外部清单）
- [ ] 回写根 `plan.md`：表头版本 v3.10.26→**v3.10.27**、前端基线、当前阶段、§2.4、§10、§11、§12
