const TOKEN_KEY = 'casp_login_token'

/** 双端统一 token 存储（uni storage，不依赖 Cookie/Session；小程序仅走 X-Login-Token） */
export const tokenStore = {
  get(): string {
    const value = uni.getStorageSync(TOKEN_KEY)
    return typeof value === 'string' ? value : ''
  },
  set(token: string): void {
    uni.setStorageSync(TOKEN_KEY, token)
  },
  clear(): void {
    uni.removeStorageSync(TOKEN_KEY)
  },
}
