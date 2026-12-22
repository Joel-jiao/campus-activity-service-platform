import { ApiError } from '@/api/types'

/** 统一错误提示：优先使用后端中文 message */
export function errorToast(err: unknown): void {
  const title = err instanceof ApiError ? err.message : '请求失败'
  uni.showToast({ icon: 'none', title })
}

export function successToast(title: string): void {
  uni.showToast({ icon: 'success', title })
}
