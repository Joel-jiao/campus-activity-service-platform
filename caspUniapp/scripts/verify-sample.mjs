#!/usr/bin/env node
/**
 * F1 门禁取证脚本（G-F1-2）：抽样响应 vs 生成模型类型逐字段比对
 *
 *   读取 target/fx-http/F1-T04-sample-*.json（curl/WebClient 实测响应），
 *   与 src/api/generated/models/<信封模型>.ts 的字段类型逐字段比对：
 *     OK            运行时类型与生成类型一致
 *     DIFF          类型不一致（门禁失败项）
 *     NULL          运行时为 null（生成模型字段为可选，登记为信息项）
 *     EXTRA         响应出现生成模型没有的字段（门禁失败项）
 *     ABSENT        生成模型字段在本次响应中未出现（信息项）
 *     UNKNOWN_MODEL 生成类型引用了不存在的模型（门禁失败项）
 *
 * 输出：target/fx-http/F1-T04-type-diff.txt
 * 约束：只读脚本，不写 src/**，不读取任何环境变量。
 */
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const scriptDir = path.dirname(fileURLToPath(import.meta.url))
const appRoot = path.resolve(scriptDir, '..')
const repoRoot = path.resolve(appRoot, '..')
const evidenceDir = path.resolve(repoRoot, 'target', 'fx-http')
const modelsDir = path.resolve(appRoot, 'src', 'api', 'generated', 'models')

const SAMPLES = [
  { file: 'F1-T04-sample-category-list.json', model: 'BaseResponse_List_ActivityCategoryVO_', endpoint: 'GET /api/activityCategory/list（匿名）' },
  { file: 'F1-T04-sample-activity-get-vo.json', model: 'BaseResponse_ActivityVO_', endpoint: 'GET /api/activity/get/vo?id=1（匿名）' },
  { file: 'F1-T04-sample-activity-page.json', model: 'BaseResponse_Page_ActivityVO_', endpoint: 'POST /api/activity/list/page/vo（匿名）' },
  { file: 'F1-T04-sample-feedback-page.json', model: 'BaseResponse_FeedbackPageVO_', endpoint: 'POST /api/activityFeedback/list/page/vo（匿名）' },
  { file: 'F1-T04-sample-get-login.json', model: 'BaseResponse_LoginUserVO_', endpoint: 'GET /api/user/get/login（登录态）' },
  { file: 'F1-T04-sample-unread-count.json', model: 'BaseResponse_long_', endpoint: 'GET /api/notification/unread/count（登录态）' },
  { file: 'F1-T04-sample-my-feedback-page.json', model: 'BaseResponse_Page_FeedbackVO_', endpoint: 'POST /api/activityFeedback/my/list/page/vo（登录态）' },
  { file: 'F1-T04-sample-activity-statistics.json', model: 'BaseResponse_ActivityStatisticsVO_', endpoint: 'GET /api/activity/statistics?id=1（登录态，40310 错误信封）' },
]

const modelCache = new Map()

function getModel(name) {
  if (modelCache.has(name)) return modelCache.get(name)
  const file = path.join(modelsDir, `${name}.ts`)
  if (!existsSync(file)) {
    modelCache.set(name, null)
    return null
  }
  const text = readFileSync(file, 'utf8')
  const fields = new Map()
  const re = /^\s{2}([A-Za-z0-9_$]+)(\?)?:\s*(.+);$/gm
  let m
  while ((m = re.exec(text)) !== null) {
    fields.set(m[1], { optional: m[2] === '?', type: m[3].trim() })
  }
  modelCache.set(name, fields)
  return fields
}

function resolveType(typeStr) {
  const t = typeStr.trim()
  if (t.startsWith('Array<') && t.endsWith('>')) {
    return { kind: 'array', item: resolveType(t.slice(6, -1)) }
  }
  if (t === 'string' || t === 'number' || t === 'boolean') {
    return { kind: 'primitive', name: t }
  }
  return { kind: 'model', name: t }
}

function typeText(type) {
  if (type.kind === 'primitive') return type.name
  if (type.kind === 'array') return `Array<${typeText(type.item)}>`
  return type.name
}

function actualText(value) {
  if (value === null) return 'null'
  if (Array.isArray(value)) return `array(${value.length})`
  if (typeof value === 'object') return `object(${Object.keys(value).length} keys)`
  return typeof value
}

function compare(value, type, pathStr, rows) {
  if (value === null) {
    rows.push({ path: pathStr, expected: typeText(type), actual: 'null', status: 'NULL' })
    return
  }
  if (type.kind === 'primitive') {
    const actual = typeof value
    rows.push({ path: pathStr, expected: type.name, actual, status: actual === type.name ? 'OK' : 'DIFF' })
    return
  }
  if (type.kind === 'array') {
    if (!Array.isArray(value)) {
      rows.push({ path: pathStr, expected: typeText(type), actual: actualText(value), status: 'DIFF' })
      return
    }
    rows.push({ path: pathStr, expected: typeText(type), actual: actualText(value), status: 'OK' })
    value.forEach((item, index) => compare(item, type.item, `${pathStr}[${index}]`, rows))
    return
  }
  const fields = getModel(type.name)
  if (!fields) {
    rows.push({ path: pathStr, expected: typeText(type), actual: actualText(value), status: 'UNKNOWN_MODEL' })
    return
  }
  if (typeof value !== 'object' || Array.isArray(value)) {
    rows.push({ path: pathStr, expected: typeText(type), actual: actualText(value), status: 'DIFF' })
    return
  }
  rows.push({ path: pathStr, expected: typeText(type), actual: actualText(value), status: 'OK' })
  for (const [key, fieldValue] of Object.entries(value)) {
    const field = fields.get(key)
    if (!field) {
      rows.push({ path: `${pathStr}.${key}`, expected: '(模型无此字段)', actual: actualText(fieldValue), status: 'EXTRA' })
      continue
    }
    compare(fieldValue, resolveType(field.type), `${pathStr}.${key}`, rows)
  }
  for (const [key, field] of fields) {
    if (!(key in value)) {
      rows.push({ path: `${pathStr}.${key}`, expected: field.type, actual: '(响应缺失)', status: 'ABSENT' })
    }
  }
}

const lines = []
const push = (s = '') => lines.push(s)
const totals = { OK: 0, DIFF: 0, NULL: 0, EXTRA: 0, ABSENT: 0, UNKNOWN_MODEL: 0 }

push(`=== F1-T04 抽样类型比对 ${new Date().toISOString()} ===`)
push(`样本数: ${SAMPLES.length}`)
push('状态说明: OK 一致 / DIFF 类型不一致（失败） / NULL 运行时 null（模型可选，信息） / EXTRA 响应多出字段（失败） / ABSENT 模型字段响应未出现（信息） / UNKNOWN_MODEL 模型缺失（失败）')
push('')

for (const sample of SAMPLES) {
  const file = path.join(evidenceDir, sample.file)
  if (!existsSync(file)) {
    push(`## ${sample.endpoint}`)
    push(`  样本文件缺失: ${sample.file}`)
    push('')
    totals.DIFF += 1
    continue
  }
  const raw = readFileSync(file, 'utf8').replace(/^\uFEFF/, '')
  const json = JSON.parse(raw)
  const rows = []
  const rootType = { kind: 'model', name: sample.model }
  compare(json, rootType, '$', rows)

  const counts = { OK: 0, DIFF: 0, NULL: 0, EXTRA: 0, ABSENT: 0, UNKNOWN_MODEL: 0 }
  rows.forEach((r) => {
    counts[r.status] += 1
    totals[r.status] += 1
  })

  push(`## ${sample.endpoint}`)
  push(`  样本: ${sample.file}；模型: ${sample.model}`)
  push(`  统计: OK=${counts.OK} DIFF=${counts.DIFF} NULL=${counts.NULL} EXTRA=${counts.EXTRA} ABSENT=${counts.ABSENT} UNKNOWN_MODEL=${counts.UNKNOWN_MODEL}`)
  push('  字段 | 期望类型 | 实际 | 状态')
  rows.forEach((r) => push(`  ${r.path} | ${r.expected} | ${r.actual} | ${r.status}`))
  push('')
}

push('--- 汇总 ---')
push(`OK=${totals.OK} DIFF=${totals.DIFF} NULL=${totals.NULL} EXTRA=${totals.EXTRA} ABSENT=${totals.ABSENT} UNKNOWN_MODEL=${totals.UNKNOWN_MODEL}`)
push('')
push('--- 重点核验（Long→string / 日期 string / 状态 number） ---')
push('id / total / current / size / pages → string；createTime / updateTime → string（yyyy-MM-dd HH:mm:ss）；code / sort / status / score → number；registered / optimizeCountSql / searchCount → boolean')
push('')
push('--- 结论 ---')
const failed = totals.DIFF + totals.EXTRA + totals.UNKNOWN_MODEL
push(failed === 0 ? 'G-F1-2 抽样类型比对：PASS' : `G-F1-2 抽样类型比对：FAIL（失败项 ${failed}）`)

mkdirSync(evidenceDir, { recursive: true })
writeFileSync(path.join(evidenceDir, 'F1-T04-type-diff.txt'), `${lines.join('\n')}\n`, 'utf8')
console.log(lines.join('\n'))
if (failed !== 0) process.exitCode = 1
