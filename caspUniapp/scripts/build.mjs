import { spawnSync } from 'node:child_process'
import { existsSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

/**
 * 生产构建入口（P0-01）：构建时注入接口地址，仓库不保存正式域名。
 * 用法：
 *   VITE_API_BASE_URL_H5=https://your-domain/api npm run build:h5
 *   VITE_API_BASE_URL_MP=https://your-domain/api npm run build:mp-weixin
 * 构建期间临时写入 .env.production.local（已被 .gitignore 忽略），结束后恢复/清理。
 */
const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const target = process.argv[2] === 'mp-weixin' ? 'mp-weixin' : 'h5'
const envKey = target === 'mp-weixin' ? 'VITE_API_BASE_URL_MP' : 'VITE_API_BASE_URL_H5'
const value = (process.env[envKey] || '').trim()

function fail(message) {
  console.error(`[build:${target}] ${message}`)
  process.exit(1)
}

if (!value) {
  fail(
    `缺少构建时环境变量 ${envKey}。示例：${envKey}=https://campus.example.edu/api npm run build:${target}`,
  )
}
if (value.includes('<') || value.includes('>')) {
  fail(`${envKey} 仍是占位值，请注入正式接口地址`)
}
if (!/^https?:\/\//i.test(value)) {
  fail(`${envKey} 必须以 http:// 或 https:// 开头`)
}
if (!/^https:\/\//i.test(value)) {
  console.warn(`[build:${target}] 警告：${envKey} 不是 HTTPS 地址，正式环境请使用 HTTPS`)
}

const localEnv = resolve(root, '.env.production.local')
const backup = existsSync(localEnv) ? readFileSync(localEnv, 'utf8') : null
writeFileSync(localEnv, `# 由 scripts/build.mjs 临时生成（构建结束后自动恢复/清理）\n${envKey}=${value}\n`, 'utf8')

const args = target === 'mp-weixin' ? ['uni', 'build', '-p', 'mp-weixin'] : ['uni', 'build']
const result = spawnSync('npx', args, {
  cwd: root,
  stdio: 'inherit',
  shell: process.platform === 'win32',
})

try {
  if (backup !== null) {
    writeFileSync(localEnv, backup, 'utf8')
  } else if (existsSync(localEnv)) {
    rmSync(localEnv)
  }
} catch (err) {
  console.warn(`[build:${target}] 恢复 .env.production.local 失败：${err instanceof Error ? err.message : String(err)}`)
}

process.exit(result.status ?? 1)
