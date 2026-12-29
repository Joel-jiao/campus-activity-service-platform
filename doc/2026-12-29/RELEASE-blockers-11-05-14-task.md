# 上线阻塞项正式评估 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | RELEASE-blockers-11-05-14 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./RELEASE-blockers-11-05-14-plan.md) |

---

## T0 基线核对（只读）

- [ ] `git status --short` / `git diff --stat` 核对工作区改动数量与范围
- [ ] 核对 `caspUniapp/.env.production`、`manifest.json`、`pages.json` 页面数
- [ ] 运行 `npm run test`、`npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin`
- [ ] 核对 `doc/release/release-checklist.md` 基线（接口数/页数/环境变量/FUNC 清单）与当前代码一致性
- [ ] 核对 `sql/` 发布补丁、种子与演示账号口令、`Dockerfile`、`application-prod.yml` 守卫项

## T1 撰写正式评估文档

- [ ] 新增 `doc/2026-12-29/RELEASE-blockers-11-05-14-build.md`
- [ ] 必须包含：Go/No-Go 结论、已具备基础、P0 阻塞项（证据/影响/解除判据/责任方）、FUNC-01～10 状态对照、生产环境变量表、发布与回滚顺序、Go/No-Go 验收门禁、P2 技术债、本轮验证记录、改动文件清单、待决策项
- [ ] 所有事实必须可回溯到文件路径或本轮实跑输出，不得只写结论

## T2 回写根 `plan.md`

- [ ] 表头：文档版本 v3.10.25→**v3.10.26**、前端基线、当前阶段
- [ ] §2.4：追加本轮评估终态
- [ ] §10 进度看板：新增评估行
- [ ] §11 下一步：新增评估记录条目
- [ ] §12 变更记录：新增 v3.10.26 行

## T3 收尾校验

- [ ] 复核三份文档落盘、链接有效、`plan.md` 回写完整
- [ ] 声明未改业务代码/配置/SQL、未写库、未 commit
