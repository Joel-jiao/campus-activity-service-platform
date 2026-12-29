import { ApiError } from '@/api/types'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { errorToast } from '@/utils/notify'

/** 小程序 wx 入口默认隐藏标志（40330 / 未开启时置 false，由页面读取） */
export const wxEntry = { visible: false }

/**
 * 页面级登录守卫（uni-app 无 vue-router，页面 onLoad 显式调用）。
 * 有 token 返回 true；否则 reLaunch 到登录页并返回 false；
 * 小程序微信用户未绑定学号（needBind）时强制进入绑定页并返回 false。
 */
export function requireLogin(redirectUrl = '/pages/login/index'): boolean {
  if (!tokenStore.get()) {
    uni.reLaunch({ url: redirectUrl })
    return false
  }
  if (useUserStore().state.needBind) {
    uni.reLaunch({ url: '/pages/wx-login/index' })
    return false
  }
  return true
}

/** 角色守卫：先登录，再比 userRole；不足提示 40101 并返回 false */
export function requireRole(role: string): boolean {
  if (!requireLogin()) {
    return false
  }
  if (useUserStore().state.role !== role) {
    errorToast(new ApiError(40101, '无权限'))
    return false
  }
  return true
}

/**
 * 鉴权类错误分码处理：http.ts 不改行为（仅 40100 清 token），
 * 跳转/提示/入口隐藏在此统一处理，避免 http 层与页面循环依赖。
 */
export function handleAuthError(err: unknown, wx = false): void {
  if (!(err instanceof ApiError)) {
    errorToast(err)
    return
  }
  switch (err.code) {
    case 40100:
      tokenStore.clear()
      useUserStore().clear()
      uni.reLaunch({ url: '/pages/login/index' })
      break
    case 40330:
      wxEntry.visible = false
      errorToast(err)
      break
    case 40331:
      errorToast(err)
      if (wx) {
        uni.reLaunch({ url: '/pages/wx-login/index' })
      }
      break
    case 40337:
      errorToast(err)
      break
    default:
      errorToast(err)
  }
}
