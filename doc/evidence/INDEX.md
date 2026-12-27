# 证据归档索引（ENG-07）

> 本文件受版本管理，仅记录归档位置、范围与校验信息，不存放原始证据内容与任何凭据。
> 归档脚本：`scripts/archive-evidence.ps1`（默认输出到仓库外 `d:\Code\campus-activity-service-platform-evidence\<yyyyMMdd-HHmmss>`）。

## 归档记录

| 归档时间 | 归档目录（仓库外） | 来源 | 复制文件数 | 敏感剔除数 | MANIFEST.sha256 |
| --- | --- | --- | --- | --- | --- |
| 2026-12-27 21:11:28 | `d:\Code\campus-activity-service-platform-evidence\20261227-211128` | `target/`（首次归档；不含 `*-backup`） | 5117 | 15 | SHA256 `5116BDA7ED0D28F09063310E978C7DB5A81A1AF1503C0436B8094880051B78A2` |
| 2026-12-27 21:16:55 | `d:\Code\campus-activity-service-platform-evidence\20261227-211655` | `target/`（**最终归档**，含本轮 `def-http` 冒烟/复扫/归档证据；不含 `*-backup`） | 5121 | 16 | SHA256 `B5AE68F27A32988C39F5701D222AAB7B992F6DED5DB21B54EEC827D428CEB498` |

### 本次归档覆盖的历史证据目录（节选）

- 安全与业务修复轮次：`sec1-http`～`sec10-http`、`bus01-http`～`bus04-http`、`p0-http`、`core-http`、`rbac-http`
- 阶段联调/交付轮次：`r4-http`～`r9-http`、`fx-http`、`ui-verify`、`demo-http`
- 测试与运行日志：`target/surefire-reports/*.txt`、`target/*.log`
- 本轮（DEFECT-closeout）：`target/def-http/`（冒烟、归档记录、复扫输出），日志 `target/def-*.log`

### 敏感剔除说明

归档脚本按凭据/密钥正则扫描，命中文件不复制并登记到归档目录 `SENSITIVE.txt`（仅记录相对路径与命中规则名，不记录内容）。最终归档剔除 16 个文件（首次 15 个 + 本轮 `def-http/T-FUNC10-scan.txt` 因列有测试虚构号段被 `real_phone` 规则保守剔除；该文件仍保留在本地 `target/def-http/`）：

- `db_password` / `phone_key`：历史环境变量基线/守卫探针文件（含变量赋值字面量）
- `real_phone`：历史证据/日志中含真实号段手机号（非 `1380000xxxx` 演示号段）

### 校验方式

```powershell
# 校验归档文件完整性（在归档目录执行）
$dest = "d:\Code\campus-activity-service-platform-evidence\20261227-211655"
Get-Content "$dest\MANIFEST.sha256" | ForEach-Object {
  $p = $_ -split ' \*', 2
  $actual = (Get-FileHash (Join-Path $dest $p[1]) -Algorithm SHA256).Hash
  if ($actual -ne $p[0]) { "MISMATCH $($p[1])" }
}
```

### 边界

- `target/*-backup` 数据库备份默认不归档（体积大且含业务数据）；确需归档时加 `-IncludeBackup` 并自行确保归档目录访问受控。
- 归档目录位于仓库外，不提交 Git；`mvn clean` 清空 `target/` 不影响已归档副本。
