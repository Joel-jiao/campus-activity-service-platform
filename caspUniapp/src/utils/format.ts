import { ApiError } from '@/api/types'

/** 活动状态文案（ActivityVO 无 statusText，前端映射；数字枚举见后端 ActivityStatusEnum） */
const ACTIVITY_STATUS_TEXT: Record<number, string> = {
  0: '待审核',
  1: '已通过',
  2: '进行中',
  3: '已结束',
  4: '已驳回',
  5: '已取消',
}

export function activityStatusText(status?: number): string {
  if (status === undefined || status === null) {
    return '-'
  }
  return ACTIVITY_STATUS_TEXT[status] ?? String(status)
}

/** 状态徽标色：正向绿 / 等待橙 / 终态灰 / 异常红 */
export function statusClass(status?: number): string {
  switch (status) {
    case 1:
    case 3:
      return 'badge badge-green'
    case 0:
    case 2:
      return 'badge badge-orange'
    case 4:
    case 5:
      return 'badge badge-gray'
    default:
      return 'badge badge-gray'
  }
}

/** 报名状态徽标色（文案用后端 statusText；0 待审核/1 已报名/2 已取消/3 已签到/4 爽约/5 驳回） */
export function signUpStatusClass(status?: number): string {
  switch (status) {
    case 1:
    case 3:
      return 'badge badge-green'
    case 0:
      return 'badge badge-orange'
    case 2:
    case 4:
    case 5:
      return 'badge badge-gray'
    default:
      return 'badge badge-gray'
  }
}

export function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms)
  })
}

/**
 * 50002（并发操作冲突）单次退避重试（D-5）：800ms 后重试一次，
 * 仍失败则抛出第二次错误；其余错误直接抛出，不重试。
 */
export async function withConcurrentRetry<T>(fn: () => Promise<T>): Promise<T> {
  try {
    return await fn()
  } catch (err) {
    if (err instanceof ApiError && err.code === 50002) {
      await sleep(800)
      return fn()
    }
    throw err
  }
}

// ===== F4 管理端追加（仅追加，不改既有导出行为） =====

/** 用户角色文案 */
export function userRoleText(role?: string): string {
  switch (role) {
    case 'user':
      return '用户'
    case 'host':
      return '活动发起人'
    case 'admin':
      return '管理员'
    case 'ban':
      return '已封禁'
    default:
      return role || '-'
  }
}

/** 通知类型文案 */
export function notifyTypeText(type?: string): string {
  switch (type) {
    case 'system':
      return '系统'
    case 'activity':
      return '活动'
    case 'audit':
      return '审核'
    case 'signUp':
      return '报名'
    case 'checkIn':
      return '签到'
    case 'credit':
      return '学分'
    default:
      return type || '-'
  }
}

/** 分值/活动属性类型文案（CORE D-2：A/B/C/D 类综测分 + 学时） */
export function creditTypeText(type?: string): string {
  switch (type) {
    case 'A':
      return 'A类思想品德素质'
    case 'B':
      return 'B类科学文化素质'
    case 'C':
      return 'C类身体心理素质'
    case 'D':
      return 'D类就业创业能力'
    case 'STUDY_HOURS':
      return '学时'
    default:
      return type || '-'
  }
}

/** 分值单位：学时为「学时」，其余为「分」 */
export function creditUnit(type?: string): string {
  return type === 'STUDY_HOURS' ? '学时' : '分'
}

/** 审计操作类型文案 */
export function operationTypeText(type?: string): string {
  switch (type) {
    case 'CREATE':
      return '新增'
    case 'UPDATE':
      return '更新'
    case 'DELETE':
      return '删除'
    case 'LOGIN':
      return '登录'
    case 'LOGOUT':
      return '登出'
    case 'EXPORT':
      return '导出'
    case 'AUDIT':
      return '审核'
    default:
      return type || '-'
  }
}

/** 签到状态文案兜底（优先用后端 statusText） */
export function checkInStatusText(status?: number): string {
  switch (status) {
    case 1:
      return '正常'
    case 2:
      return '迟到'
    case 3:
      return '补签'
    case 4:
      return '无效'
    default:
      return status === undefined || status === null ? '-' : String(status)
  }
}

/** 签到类型文案兜底（优先用后端 checkInTypeText） */
export function checkInTypeText(type?: number): string {
  switch (type) {
    case 1:
      return '扫码'
    case 2:
      return '手动'
    case 3:
      return '定位'
    case 4:
      return '补签'
    default:
      return type === undefined || type === null ? '-' : String(type)
  }
}

/** 剩余名额：max=0 表示不限；否则 max(0, max-current) */
export function formatRemaining(max?: number, current?: number): string {
  const maxNum = Number(max ?? 0)
  if (maxNum <= 0) {
    return '不限'
  }
  const curNum = Number(current ?? 0)
  return String(Math.max(0, maxNum - curNum))
}

/** 报名状态文案兜底（优先用后端 statusText） */
export function signUpStatusText(status?: number): string {
  switch (status) {
    case 0:
      return '待审核'
    case 1:
      return '已报名'
    case 2:
      return '已取消'
    case 3:
      return '已签到'
    case 4:
      return '爽约'
    case 5:
      return '已驳回'
    default:
      return status === undefined || status === null ? '-' : String(status)
  }
}

/** 空值判断（null/undefined/空串/纯空白） */
export function isBlank(value: unknown): boolean {
  if (value === undefined || value === null) {
    return true
  }
  return typeof value === 'string' && value.trim() === ''
}

/** 日期（yyyy-MM-dd）与时间（HH:mm）组合为 yyyy-MM-dd HH:mm:ss */
export function combineDateTime(date: string, time: string): string {
  if (!date || !time) {
    return ''
  }
  const normalizedTime = time.length >= 8 ? time.slice(0, 8) : `${time}:00`
  return `${date} ${normalizedTime}`
}

/** 前端校验/本地提示（不经过 ApiError；仅 F4 管理端使用） */
export function showTip(message: string): void {
  uni.showToast({ icon: 'none', title: message })
}

/** 剔除空串/null/undefined 查询参数，避免后端把空串当过滤条件 */
export function stripEmptyParams<T extends Record<string, unknown>>(query: T): T {
  const body: Record<string, unknown> = { ...query }
  Object.keys(body).forEach((key) => {
    const value = body[key]
    if (value === '' || value === undefined || value === null) {
      delete body[key]
    }
  })
  return body as T
}
