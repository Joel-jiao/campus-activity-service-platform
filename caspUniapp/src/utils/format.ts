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
