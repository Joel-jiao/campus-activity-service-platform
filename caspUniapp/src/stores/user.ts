import { reactive } from 'vue'
import { getLoginUser } from '@/api/modules/user'
import type { LoginUserVO } from '@/api/generated'
import { tokenStore } from '@/api/token'

/**
 * 用户态 store（F2）：模块级 reactive 单例，不引入 Pinia。
 * token 真值只在 tokenStore（casp_login_token），本 store 只镜像用户资料/角色/绑定态。
 */
export interface UserState {
  profile: LoginUserVO | null
  role: string
  needBind: boolean
  restored: boolean
}

const state = reactive<UserState>({
  profile: null,
  role: '',
  needBind: false,
  restored: false,
})

/** 供 App.vue onLaunch / 页面 onLoad 调用：按 token 恢复登录态 */
async function restore(): Promise<void> {
  if (!tokenStore.get()) {
    state.profile = null
    state.role = ''
    state.needBind = false
    state.restored = true
    return
  }
  try {
    const user = await getLoginUser()
    state.profile = user
    state.role = typeof user.userRole === 'string' ? user.userRole : ''
    state.restored = true
  } catch {
    // 40100 已由 http.ts 清 token；此处仅清镜像态，不阻断启动
    tokenStore.clear()
    state.profile = null
    state.role = ''
    state.needBind = false
    state.restored = true
  }
}

function setLogin(user: LoginUserVO): void {
  state.profile = user
  state.role = typeof user.userRole === 'string' ? user.userRole : ''
  state.restored = true
}

function setNeedBind(value: boolean): void {
  state.needBind = value
}

function clear(): void {
  state.profile = null
  state.role = ''
  state.needBind = false
  state.restored = false
}

export function useUserStore() {
  return {
    state,
    restore,
    setLogin,
    setNeedBind,
    clear,
  }
}
