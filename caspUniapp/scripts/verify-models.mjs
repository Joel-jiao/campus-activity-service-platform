#!/usr/bin/env node
/**
 * F1 门禁取证脚本（G-F1-3）：泛型/继承模型核验
 *
 *   1) 输出关键 definition → 生成模型名映射、字段清单与类型
 *      （Page«FeedbackVO» / FeedbackPageVO / BaseResponse«Page«FeedbackVO»» / BaseResponse«long» /
 *        Page«UserVO» / BaseResponse«List«ActivityCategoryVO»»）
 *   2) 断言 Page«FeedbackVO» 与 FeedbackPageVO 字段无丢失（与 plan §2.1 一致），并断言 int64 字段为 string
 *   3) 校验全部模型名与字段名为合法 TS 标识符、文件内 export type 名与文件名一致
 *   4) 校验清洗后无重名冲突（不同 «» 组合不得映射到同一模型名）
 *   5) 记录 raw spec 的 allOf / enum 出现次数（事实留证）
 *
 * 输出：target/fx-http/F1-T05-generic-models.txt
 * 约束：只读脚本，不写 src/**，不读取任何环境变量。
 */
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const scriptDir = path.dirname(fileURLToPath(import.meta.url))
const appRoot = path.resolve(scriptDir, '..')
const repoRoot = path.resolve(appRoot, '..')
const evidenceDir = path.resolve(repoRoot, 'target', 'fx-http')
const rawSpecPath = path.join(evidenceDir, 'F1-api-docs-raw.json')
const modelsDir = path.resolve(appRoot, 'src', 'api', 'generated', 'models')

const rawText = readFileSync(rawSpecPath, 'utf8')
const rawSpec = JSON.parse(rawText)
const definitionNames = Object.keys(rawSpec.definitions || {})

function toModelName(definitionName) {
  return definitionName
    .replace(/[«»]/g, '_')
    .replace(/[^A-Za-z0-9_$]/g, '_')
    .replace(/_+/g, '_')
}

const IDENTIFIER = /^[A-Za-z_$][A-Za-z0-9_$]*$/

function parseModel(modelName) {
  const file = path.join(modelsDir, `${modelName}.ts`)
  if (!existsSync(file)) return null
  const text = readFileSync(file, 'utf8')
  const exportMatch = text.match(/export type ([A-Za-z0-9_$]+) = \{/)
  const fields = []
  const fieldRe = /^\s{2}([A-Za-z0-9_$]+)(\?)?:\s*(.+);$/gm
  let m
  while ((m = fieldRe.exec(text)) !== null) {
    fields.push({ name: m[1], optional: m[2] === '?', type: m[3].trim() })
  }
  return { file, exportedName: exportMatch ? exportMatch[1] : null, fields, text }
}

const lines = []
const push = (s = '') => lines.push(s)
const problems = []

push(`=== F1-T05 泛型/继承模型核验 ${new Date().toISOString()} ===`)
push(`raw spec: ${path.relative(repoRoot, rawSpecPath)}`)
push(`definitions: ${definitionNames.length}`)
push(`allOf 出现次数: ${(rawText.match(/"allOf"/g) || []).length}`)
push(`enum 出现次数: ${(rawText.match(/"enum"/g) || []).length}`)
push('')

const FOCUS = [
  'Page«FeedbackVO»',
  'FeedbackPageVO',
  'BaseResponse«Page«FeedbackVO»»',
  'BaseResponse«long»',
  'Page«UserVO»',
  'BaseResponse«List«ActivityCategoryVO»»',
]

const EXPECTED_FIELDS = {
  'Page«FeedbackVO»': {
    countId: 'string',
    current: 'string',
    maxLimit: 'string',
    optimizeCountSql: 'boolean',
    orders: 'Array<OrderItem>',
    pages: 'string',
    records: 'Array<FeedbackVO>',
    searchCount: 'boolean',
    size: 'string',
    total: 'string',
  },
  FeedbackPageVO: {
    countId: 'string',
    current: 'string',
    maxLimit: 'string',
    optimizeCountSql: 'boolean',
    orders: 'Array<OrderItem>',
    pages: 'string',
    records: 'Array<FeedbackVO>',
    searchCount: 'boolean',
    size: 'string',
    total: 'string',
    avgScore: 'number',
    totalCount: 'string',
    scoreDistribution: 'Array<FeedbackScoreDistVO>',
  },
}

push('--- 重点模型映射与字段 ---')
for (const def of FOCUS) {
  const modelName = toModelName(def)
  const model = parseModel(modelName)
  push(`${def} → ${modelName}`)
  if (!model) {
    problems.push(`模型文件缺失：${modelName}（definition ${def}）`)
    continue
  }
  push(`  export type: ${model.exportedName}；字段数: ${model.fields.length}`)
  model.fields.forEach((f) => push(`  ${f.name}${f.optional ? '?' : ''}: ${f.type}`))
  const expected = EXPECTED_FIELDS[def]
  if (expected) {
    const actualNames = model.fields.map((f) => f.name).sort()
    const expectedNames = Object.keys(expected).sort()
    const lost = expectedNames.filter((n) => !actualNames.includes(n))
    const extra = actualNames.filter((n) => !expectedNames.includes(n))
    if (lost.length) problems.push(`${def} 字段丢失：${lost.join(', ')}`)
    if (extra.length) problems.push(`${def} 多出字段：${extra.join(', ')}`)
    const typeMismatch = model.fields
      .filter((f) => expected[f.name] && expected[f.name] !== f.type)
      .map((f) => `${f.name}: 期望 ${expected[f.name]} 实际 ${f.type}`)
    if (typeMismatch.length) problems.push(`${def} 字段类型不符：${typeMismatch.join('; ')}`)
    push(`  字段完整性: 期望 ${expectedNames.length} / 实际 ${actualNames.length}；丢失 ${lost.length}；多出 ${extra.length}；类型不符 ${typeMismatch.length}`)
  }
  push('')
}

push('--- 全部模型标识符与命名一致性 ---')
const modelFiles = readdirSync(modelsDir).filter((f) => f.endsWith('.ts')).map((f) => f.replace(/\.ts$/, ''))
let badIdentifier = 0
let nameMismatch = 0
let badFieldIdentifier = 0
for (const modelName of modelFiles) {
  if (!IDENTIFIER.test(modelName)) {
    badIdentifier += 1
    problems.push(`非法模型名：${modelName}`)
  }
  const model = parseModel(modelName)
  if (!model) continue
  if (model.exportedName !== modelName) {
    nameMismatch += 1
    problems.push(`export type 名与文件名不一致：${modelName} vs ${model.exportedName}`)
  }
  for (const f of model.fields) {
    if (!IDENTIFIER.test(f.name)) {
      badFieldIdentifier += 1
      problems.push(`非法字段名：${modelName}.${f.name}`)
    }
  }
}
push(`模型文件数: ${modelFiles.length}`)
push(`非法模型名: ${badIdentifier}`)
push(`export 名与文件名不一致: ${nameMismatch}`)
push(`非法字段名: ${badFieldIdentifier}`)
push('')

push('--- 模型名冲突检查（definition → 模型名） ---')
const byModel = new Map()
for (const def of definitionNames) {
  const model = toModelName(def)
  if (!byModel.has(model)) byModel.set(model, [])
  byModel.get(model).push(def)
}
const collisions = [...byModel.entries()].filter(([, defs]) => defs.length > 1)
push(`冲突数: ${collisions.length}`)
collisions.forEach(([model, defs]) => {
  problems.push(`模型名冲突：${model} ← ${defs.join(' / ')}`)
  push(`${model} ← ${defs.join(' / ')}`)
})
push('')

push('--- 含书名号的 definition 全量映射 ---')
definitionNames
  .filter((d) => d.includes('«') || d.includes('»'))
  .forEach((d) => push(`${d}\t→\t${toModelName(d)}`))
push('')

push('--- 问题清单 ---')
push(problems.length ? problems.join('\n') : '(无)')
push('')
push('--- 结论 ---')
push(problems.length ? 'G-F1-3 泛型/继承模型核验：FAIL' : 'G-F1-3 泛型/继承模型核验：PASS')

mkdirSync(evidenceDir, { recursive: true })
writeFileSync(path.join(evidenceDir, 'F1-T05-generic-models.txt'), `${lines.join('\n')}\n`, 'utf8')
console.log(lines.join('\n'))
if (problems.length) process.exitCode = 1
