#!/usr/bin/env node
/**
 * F1 门禁取证脚本（G-F1-1）：业务端点覆盖核对
 *
 *   1) 解析 target/fx-http/F1-api-docs-raw.json（原始 spec）枚举 operation，过滤业务端点
 *      （排除 /api/ 与 /api/setMenu），断言数量 = 65
 *   2) 收集每个 operation 的 body $ref / query / formData / responses.200 schema
 *   3) 用「类型来源 = 归一化快照」解析 data 实际 TS 类型（int64 已改写为 string）
 *   4) 按生成器命名规则（« » → _）映射模型名，核对 src/api/generated/models/*.ts 存在且 index.ts 导出
 *   5) 若 src/api/modules 存在：解析模块函数，核对 65 条业务路径覆盖、路径无 /api 前缀，并输出端点矩阵
 *
 * 输出：
 *   target/fx-http/F1-T03-coverage.txt        覆盖表 + 缺失项 + 模块覆盖段
 *   target/fx-http/F1-T08-endpoint-matrix.txt 端点矩阵（模块 / 函数名 / method / 路径 / 入参 / 返回类型）
 *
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
const normalizedSpecPath = path.join(evidenceDir, 'F1-api-docs-normalized.json')
const generatedDir = path.resolve(appRoot, 'src', 'api', 'generated')
const modelsDir = path.join(generatedDir, 'models')
const indexPath = path.join(generatedDir, 'index.ts')
const modulesDir = path.resolve(appRoot, 'src', 'api', 'modules')

const EXPECTED_BUSINESS_OPS = 65
const NON_BUSINESS_PATHS = new Set(['/api/', '/api/setMenu'])
const METHODS = ['get', 'post', 'put', 'delete', 'patch', 'head', 'options']

const rawSpec = JSON.parse(readFileSync(rawSpecPath, 'utf8'))
const normalizedSpec = JSON.parse(readFileSync(normalizedSpecPath, 'utf8'))

/**
 * 生成器模型命名规则（实测 103/103 双向吻合）：
 *   书名号 « » → 下划线；其余非标识符字符 → 下划线；连续下划线折叠为一个
 *   例：BaseResponse«Page«ActivityVO»» → BaseResponse_Page_ActivityVO_
 */
function toModelName(definitionName) {
  return definitionName
    .replace(/[«»]/g, '_')
    .replace(/[^A-Za-z0-9_$]/g, '_')
    .replace(/_+/g, '_')
}

function refName(ref) {
  return ref.replace('#/definitions/', '')
}

function primitiveTs(schema) {
  if (!schema || typeof schema !== 'object') return 'unknown'
  if (schema.$ref) return toModelName(refName(schema.$ref))
  if (schema.type === 'array') {
    const item = schema.items || {}
    return `Array<${primitiveTs(item)}>`
  }
  switch (schema.type) {
    case 'string':
      return 'string'
    case 'integer':
    case 'number':
      return 'number'
    case 'boolean':
      return 'boolean'
    case 'file':
      return 'File'
    default:
      return schema.type ? String(schema.type) : 'unknown'
  }
}

/** 解析 BaseResponse«X».data 的 TS 类型（类型来源：归一化快照） */
function resolveDataType(definitionName) {
  const def = normalizedSpec.definitions && normalizedSpec.definitions[definitionName]
  if (!def || !def.properties || !def.properties.data) return 'unknown'
  return primitiveTs(def.properties.data)
}

function schemaModelNames(schema, collector) {
  if (!schema || typeof schema !== 'object') return
  if (schema.$ref) collector.add(toModelName(refName(schema.$ref)))
  if (schema.items) schemaModelNames(schema.items, collector)
}

const operations = []
for (const [specPath, pathItem] of Object.entries(rawSpec.paths || {})) {
  for (const method of METHODS) {
    const op = pathItem[method]
    if (!op) continue
    operations.push({ specPath, method, op, business: !NON_BUSINESS_PATHS.has(specPath) })
  }
}

const businessOps = operations.filter((o) => o.business)

const indexText = existsSync(indexPath) ? readFileSync(indexPath, 'utf8') : ''
const indexExports = new Set()
for (const m of indexText.matchAll(/export type \{ ([A-Za-z0-9_$]+) \} from '\.\/models\/([A-Za-z0-9_$]+)'/g)) {
  indexExports.add(m[1])
}
const modelFiles = existsSync(modelsDir)
  ? new Set(readdirSync(modelsDir).filter((f) => f.endsWith('.ts')).map((f) => f.replace(/\.ts$/, '')))
  : new Set()

const rows = []
const missing = []
const expectedModels = new Set()

for (const { specPath, method, op } of businessOps) {
  const params = op.parameters || []
  // 类型解析一律取归一化快照（int64 已改写为 string），$ref 结构与 raw 一致
  const normOp = (normalizedSpec.paths && normalizedSpec.paths[specPath] && normalizedSpec.paths[specPath][method]) || {}
  const normParams = normOp.parameters || []
  const normByName = new Map(normParams.map((p) => [p.name, p]))

  const bodyParam = params.find((p) => p.in === 'body')
  const queryParams = params.filter((p) => p.in === 'query')
  const formDataParams = params.filter((p) => p.in === 'formData')

  const modelNames = new Set()
  let bodyDesc = '-'
  if (bodyParam && bodyParam.schema) {
    schemaModelNames(bodyParam.schema, modelNames)
    const normBody = normByName.get(bodyParam.name)
    bodyDesc = `${bodyParam.name}: ${primitiveTs(normBody && normBody.schema ? normBody.schema : bodyParam.schema)}`
  }

  const queryDesc = queryParams.length
    ? queryParams
        .map((p) => {
          if (p.schema && p.schema.$ref) modelNames.add(toModelName(refName(p.schema.$ref)))
          const normParam = normByName.get(p.name) || p
          const type = normParam.schema ? primitiveTs(normParam.schema) : primitiveTs(normParam)
          return `${p.name}${p.required ? '!' : ''}:${type}`
        })
        .join(', ')
    : '-'

  const formDesc = formDataParams.length
    ? formDataParams
        .map((p) => {
          const normParam = normByName.get(p.name) || p
          return `${p.name}${p.required ? '!' : ''}:${primitiveTs(normParam)}`
        })
        .join(', ')
    : '-'

  const resp200 = op.responses && (op.responses['200'] || op.responses[200])
  let respDesc = '(无 schema)'
  let dataType = 'void'
  if (resp200 && resp200.schema) {
    schemaModelNames(resp200.schema, modelNames)
    if (resp200.schema.$ref) {
      const defName = refName(resp200.schema.$ref)
      respDesc = toModelName(defName)
      dataType = resolveDataType(defName)
    } else {
      respDesc = primitiveTs(resp200.schema)
      dataType = respDesc
    }
  }

  for (const name of modelNames) expectedModels.add(name)

  const hit = [...modelNames].every((name) => modelFiles.has(name) && indexExports.has(name))
  const missingForOp = [...modelNames].filter((name) => !(modelFiles.has(name) && indexExports.has(name)))
  if (!hit) {
    missing.push(`${method.toUpperCase()} ${specPath} → 缺失模型: ${missingForOp.join(', ')}`)
  }

  rows.push({
    method: method.toUpperCase(),
    specPath,
    bizPath: specPath.replace(/^\/api/, ''),
    operationId: op.operationId || '-',
    bodyDesc,
    queryDesc,
    formDesc,
    respDesc,
    dataType,
    hit: hit ? 'OK' : `MISS(${missingForOp.join(',')})`,
  })
}

const definitionNames = Object.keys(rawSpec.definitions || {})
const nameMap = definitionNames.map((d) => ({ def: d, model: toModelName(d) }))
const collision = new Map()
for (const { def, model } of nameMap) {
  if (!collision.has(model)) collision.set(model, [])
  collision.get(model).push(def)
}
const collisions = [...collision.entries()].filter(([, defs]) => defs.length > 1)
const defsWithoutModel = nameMap.filter(({ model }) => !modelFiles.has(model))
const modelsWithoutDef = [...modelFiles].filter((m) => !collision.has(m))

/** 模块解析：函数名 / 入参 / 返回类型 / 路径 / method */
function readBalanced(text, openIdx, openChar, closeChar) {
  let depth = 0
  for (let i = openIdx; i < text.length; i += 1) {
    const ch = text[i]
    if (ch === openChar) depth += 1
    else if (ch === closeChar) {
      depth -= 1
      if (depth === 0) return { inner: text.slice(openIdx + 1, i), end: i }
    }
  }
  return null
}

function scanModules() {
  if (!existsSync(modulesDir)) return null
  const files = readdirSync(modulesDir).filter((f) => f.endsWith('.ts')).sort()
  const functions = []
  for (const file of files) {
    const text = readFileSync(path.join(modulesDir, file), 'utf8')
    const fnRe = /export\s+(?:async\s+)?function\s+([A-Za-z0-9_$]+)\s*\(/g
    let match
    while ((match = fnRe.exec(text)) !== null) {
      const name = match[1]
      const paramsBalanced = readBalanced(text, match.index + match[0].length - 1, '(', ')')
      if (!paramsBalanced) continue
      const afterParamsIdx = paramsBalanced.end + 1
      const promiseRel = text.slice(afterParamsIdx).indexOf('Promise<')
      let returnType = '?'
      let bodySearchFrom = afterParamsIdx
      if (promiseRel >= 0) {
        const promiseOpenIdx = afterParamsIdx + promiseRel + 'Promise'.length
        const ret = readBalanced(text, promiseOpenIdx, '<', '>')
        if (ret) {
          returnType = ret.inner.replace(/\s+/g, ' ').trim()
          bodySearchFrom = ret.end + 1
        }
      }
      const braceIdx = text.indexOf('{', bodySearchFrom)
      const bodyBalanced = braceIdx >= 0 ? readBalanced(text, braceIdx, '{', '}') : null
      const body = bodyBalanced ? bodyBalanced.inner : ''

      let url = '?'
      const m1 = body.match(/url:\s*(?:BASE_URL\s*\+\s*)?'(\/[^']*)'/)
      const m2 = body.match(/\b(?:get|post)\s*(?:<[^>]*>)?\s*\(\s*'(\/[^']*)'/)
      const m3 = body.match(/'(\/[^']*)'/)
      if (m1) url = m1[1]
      else if (m2) url = m2[1]
      else if (m3) url = m3[1]

      let method = '?'
      if (/\bget\s*</.test(body)) method = 'GET'
      else if (/\bpost\s*</.test(body)) method = 'POST'
      else if (/uni\.uploadFile/.test(body)) method = 'POST(multipart)'
      else {
        const m = body.match(/requestBinary\s*\(\s*'[^']*'\s*,\s*'([A-Z]+)'/)
        const m2 = body.match(/method:\s*'([A-Z]+)'/)
        if (m) method = m[1]
        else if (m2) method = m2[1]
      }

      functions.push({
        module: file.replace(/\.ts$/, ''),
        name,
        params: paramsBalanced.inner.replace(/\s+/g, ' ').trim() || '-',
        returnType,
        url,
        method,
      })
    }
  }
  return functions
}

const moduleFunctions = scanModules()
const lines = []
const push = (s = '') => lines.push(s)

push(`=== F1-T03 覆盖核对 ${new Date().toISOString()} ===`)
push(`raw spec       : ${path.relative(repoRoot, rawSpecPath)}`)
push(`normalized spec: ${path.relative(repoRoot, normalizedSpecPath)}`)
push(`paths 键        : ${Object.keys(rawSpec.paths || {}).length}`)
push(`operation 总数  : ${operations.length}`)
push(`业务 operation  : ${businessOps.length}（期望 ${EXPECTED_BUSINESS_OPS}）`)
push(`definitions     : ${definitionNames.length}`)
push(`生成模型文件    : ${modelFiles.size}`)
push(`index.ts 导出   : ${indexExports.size}`)
push(`业务路径期望模型: ${expectedModels.size}`)
push(`模型名冲突      : ${collisions.length}`)
push(`definition 无模型: ${defsWithoutModel.length}`)
push(`模型无 definition: ${modelsWithoutDef.length}`)
push('')
push('--- 65 业务端点覆盖表（模型命中） ---')
push('序号 | METHOD | 业务路径(无/api) | operationId | body入参 | query | formData | resp200模型 | data类型 | 命中')
rows.forEach((r, i) => {
  push(
    `${i + 1} | ${r.method} | ${r.bizPath} | ${r.operationId} | ${r.bodyDesc} | ${r.queryDesc} | ${r.formDesc} | ${r.respDesc} | ${r.dataType} | ${r.hit}`,
  )
})
push('')
push('--- 缺失项 ---')
push(missing.length ? missing.join('\n') : '(无)')
push('')
push('--- definition → 模型名映射（全部） ---')
nameMap.forEach(({ def, model }) => push(`${def}\t${model}\t${modelFiles.has(model) ? 'OK' : 'MISS'}`))
push('')
push('--- 模型名冲突 ---')
push(collisions.length ? collisions.map(([model, defs]) => `${model} ← ${defs.join(' / ')}`).join('\n') : '(无)')
push('')
push('--- definition 无对应模型文件 ---')
push(defsWithoutModel.length ? defsWithoutModel.map((d) => `${d.def} → ${d.model}`).join('\n') : '(无)')
push('')
push('--- 模型文件无对应 definition ---')
push(modelsWithoutDef.length ? modelsWithoutDef.join('\n') : '(无)')
push('')

if (moduleFunctions === null) {
  push('--- 模块覆盖 ---')
  push('src/api/modules 尚未创建（T6 前），本段留空')
} else {
  const byUrl = new Map()
  for (const fn of moduleFunctions) {
    if (!byUrl.has(fn.url)) byUrl.set(fn.url, [])
    byUrl.get(fn.url).push(fn)
  }
  const expectedPaths = rows.map((r) => r.bizPath)
  const missingPaths = expectedPaths.filter((p) => !byUrl.has(p))
  const extraPaths = [...byUrl.keys()].filter((p) => !expectedPaths.includes(p))
  const withApiPrefix = moduleFunctions.filter((fn) => fn.url.startsWith('/api'))
  push('--- 模块覆盖 ---')
  push(`模块文件数      : ${new Set(moduleFunctions.map((f) => f.module)).size}`)
  push(`模块函数数      : ${moduleFunctions.length}`)
  push(`覆盖业务路径    : ${expectedPaths.length - missingPaths.length}/${expectedPaths.length}`)
  push(`缺失路径        : ${missingPaths.length ? missingPaths.join(', ') : '(无)'}`)
  push(`多余路径        : ${extraPaths.length ? extraPaths.join(', ') : '(无)'}`)
  push(`路径含 /api 前缀: ${withApiPrefix.length ? withApiPrefix.map((f) => `${f.module}.${f.name}:${f.url}`).join(', ') : '(无)'}`)
  push('')
  push('路径 → 模块函数')
  expectedPaths.forEach((p) => {
    const fns = byUrl.get(p) || []
    push(`${p}\t${fns.length ? fns.map((f) => `${f.module}.${f.name}(${f.method})`).join(', ') : 'MISS'}`)
  })

  const matrix = []
  matrix.push(`=== F1-T08 端点矩阵 ${new Date().toISOString()} ===`)
  matrix.push('模块 | 函数名 | method | 路径(无/api) | 入参 | 返回类型')
  moduleFunctions
    .slice()
    .sort((a, b) => (a.module === b.module ? (a.name < b.name ? -1 : 1) : a.module < b.module ? -1 : 1))
    .forEach((f) => matrix.push(`${f.module} | ${f.name} | ${f.method} | ${f.url} | ${f.params} | Promise<${f.returnType}>`))
  matrix.push('')
  matrix.push(`函数总数: ${moduleFunctions.length}；业务路径覆盖: ${expectedPaths.length - missingPaths.length}/${expectedPaths.length}`)
  mkdirSync(evidenceDir, { recursive: true })
  writeFileSync(path.join(evidenceDir, 'F1-T08-endpoint-matrix.txt'), `${matrix.join('\n')}\n`, 'utf8')
}

push('')
push('--- 结论 ---')
const ok =
  businessOps.length === EXPECTED_BUSINESS_OPS &&
  missing.length === 0 &&
  collisions.length === 0 &&
  defsWithoutModel.length === 0 &&
  modelsWithoutDef.length === 0
push(ok ? 'G-F1-1 覆盖核对：PASS' : 'G-F1-1 覆盖核对：FAIL')
if (moduleFunctions !== null) {
  const expectedPaths = rows.map((r) => r.bizPath)
  const covered = moduleFunctions.filter((f) => expectedPaths.includes(f.url)).length
  push(`模块路径覆盖（${covered} 个函数命中业务路径）：${covered >= EXPECTED_BUSINESS_OPS ? 'PASS' : 'FAIL'}`)
}

mkdirSync(evidenceDir, { recursive: true })
writeFileSync(path.join(evidenceDir, 'F1-T03-coverage.txt'), `${lines.join('\n')}\n`, 'utf8')
console.log(lines.join('\n'))
if (!ok) process.exitCode = 1
