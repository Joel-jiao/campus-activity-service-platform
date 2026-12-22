#!/usr/bin/env node
/**
 * F1 接口层生成流水线（D-3 / D-5）
 *
 *   1) 拉取 /v2/api-docs（默认 http://localhost:8101/api/v2/api-docs；--input 可覆盖为 URL 或本地文件）
 *   2) 规格归一化：递归把 { type:'integer', format:'int64' } 改写为 { type:'string' } 并删除 format
 *      —— 仅动 int64；int32 / number / boolean / date-time 一律不改
 *   3) 落盘原始与归一化快照（target/fx-http/F1-api-docs-raw.json / F1-api-docs-normalized.json）
 *   4) 以归一化文件为 --input 调用 openapi-typescript-codegen（models-only）
 *   5) 输出摘要（模型文件数 / 产物总字节 / 改写计数 / 耗时 / 退出码）
 *
 * 约束：不读取任何环境变量；不手改 src/api/generated；生成前清空输出目录以保证可重复；
 *       --out 仅允许指向名为 generated 的目录（防止误删其他源码）。
 */
import { spawnSync } from 'node:child_process'
import { existsSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const scriptDir = path.dirname(fileURLToPath(import.meta.url))
const appRoot = path.resolve(scriptDir, '..')
const repoRoot = path.resolve(appRoot, '..')
const evidenceDir = path.resolve(repoRoot, 'target', 'fx-http')

const DEFAULT_INPUT = 'http://localhost:8101/api/v2/api-docs'
const DEFAULT_OUT = 'src/api/generated'
const GENERATOR_BIN = path.resolve(appRoot, 'node_modules', 'openapi-typescript-codegen', 'bin', 'index.js')

function parseArgs(argv) {
  const args = { input: DEFAULT_INPUT, out: DEFAULT_OUT }
  for (let i = 0; i < argv.length; i += 1) {
    const key = argv[i]
    if (key === '--input' || key === '-i') {
      args.input = argv[i + 1]
      i += 1
    } else if (key === '--out' || key === '-o') {
      args.out = argv[i + 1]
      i += 1
    } else {
      throw new Error(`未知参数：${key}（仅支持 --input <url|file> 与 --out <dir>）`)
    }
  }
  if (!args.input || !args.out) {
    throw new Error('参数缺失：--input 与 --out 均需要取值')
  }
  return args
}

async function loadSpecText(input) {
  if (/^https?:\/\//i.test(input)) {
    const res = await fetch(input, { signal: AbortSignal.timeout(30000) })
    if (!res.ok) {
      throw new Error(`拉取接口文档失败：HTTP ${res.status} ${res.statusText}（${input}）`)
    }
    return await res.text()
  }
  const file = path.resolve(appRoot, input)
  if (!existsSync(file)) {
    throw new Error(`本地规格文件不存在：${file}`)
  }
  return readFileSync(file, 'utf8')
}

/** 递归归一化：仅 { type:'integer', format:'int64' } → { type:'string' }（删除 format） */
function normalizeInt64(node, stats) {
  if (Array.isArray(node)) {
    for (const item of node) normalizeInt64(item, stats)
    return node
  }
  if (node && typeof node === 'object') {
    if (node.type === 'integer' && node.format === 'int64') {
      node.type = 'string'
      delete node.format
      stats.rewritten += 1
    } else if (node.format === 'int64') {
      stats.skipped += 1
    }
    for (const key of Object.keys(node)) normalizeInt64(node[key], stats)
  }
  return node
}

function walkFiles(dir, base = dir) {
  const out = []
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) {
      out.push(...walkFiles(full, base))
    } else if (entry.isFile()) {
      out.push({ rel: path.relative(base, full).split(path.sep).join('/'), size: statSync(full).size })
    }
  }
  return out.sort((a, b) => (a.rel < b.rel ? -1 : a.rel > b.rel ? 1 : 0))
}

async function main() {
  const startedAt = Date.now()
  const args = parseArgs(process.argv.slice(2))
  const outDir = path.resolve(appRoot, args.out)
  if (path.basename(outDir) !== 'generated') {
    throw new Error(`--out 仅允许指向名为 generated 的目录（防止误删源码）：${args.out}`)
  }

  console.log(`[gen-api] input       : ${args.input}`)
  console.log(`[gen-api] outDir      : ${path.relative(appRoot, outDir)}`)

  const rawText = await loadSpecText(args.input)
  const spec = JSON.parse(rawText)
  const stats = { rewritten: 0, skipped: 0 }
  normalizeInt64(spec, stats)

  mkdirSync(evidenceDir, { recursive: true })
  const rawPath = path.join(evidenceDir, 'F1-api-docs-raw.json')
  const normalizedPath = path.join(evidenceDir, 'F1-api-docs-normalized.json')
  writeFileSync(rawPath, rawText.endsWith('\n') ? rawText : `${rawText}\n`, 'utf8')
  writeFileSync(normalizedPath, `${JSON.stringify(spec, null, 2)}\n`, 'utf8')
  console.log(`[gen-api] raw 快照    : ${path.relative(repoRoot, rawPath)}`)
  console.log(`[gen-api] 归一化快照  : ${path.relative(repoRoot, normalizedPath)}`)
  console.log(`[gen-api] int64→string: 改写 ${stats.rewritten} 处；format=int64 但 type≠integer 跳过 ${stats.skipped} 处`)

  if (existsSync(outDir)) {
    rmSync(outDir, { recursive: true, force: true })
  }
  mkdirSync(outDir, { recursive: true })

  const generatorArgs = [
    GENERATOR_BIN,
    '--input',
    normalizedPath,
    '--output',
    outDir,
    '--exportModels',
    'true',
    '--exportCore',
    'false',
    '--exportServices',
    'false',
    '--exportSchemas',
    'false',
    '--useUnionTypes',
    '--indent',
    '2',
  ]
  const result = spawnSync(process.execPath, generatorArgs, { cwd: appRoot, stdio: 'inherit' })
  const exitCode = typeof result.status === 'number' ? result.status : 1

  const files = walkFiles(outDir)
  const modelFiles = files.filter((f) => f.rel.startsWith('models/'))
  const totalBytes = files.reduce((sum, f) => sum + f.size, 0)
  const topEntries = readdirSync(outDir, { withFileTypes: true })
    .map((e) => (e.isDirectory() ? `${e.name}/` : e.name))
    .sort()

  console.log(`[gen-api] 顶层条目    : ${topEntries.join(', ')}`)
  console.log(`[gen-api] 产物文件数  : ${files.length}（models/ 下 ${modelFiles.length}）`)
  console.log(`[gen-api] 产物总字节  : ${totalBytes}`)
  console.log(`[gen-api] 耗时        : ${Date.now() - startedAt} ms`)
  console.log(`[gen-api] openapi 退出码: ${exitCode}`)

  if (exitCode !== 0) {
    process.exitCode = exitCode
  }
}

main().catch((error) => {
  console.error(`[gen-api] 失败：${error && error.message ? error.message : error}`)
  process.exitCode = 1
})
