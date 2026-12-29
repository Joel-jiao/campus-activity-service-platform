import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/types'
import { tokenStore } from '@/api/token'
import { useUserStore } from '@/stores/user'
import { handleAuthError, requireLogin, requireRole, wxEntry } from '@/utils/auth'

const TOKEN_KEY = 'casp_login_token'

let storage: Record<string, unknown>
let reLaunchMock: ReturnType<typeof vi.fn>
let showToastMock: ReturnType<typeof vi.fn>

beforeEach(() => {
  storage = {}
  reLaunchMock = vi.fn()
  showToastMock = vi.fn()
  ;(globalThis as unknown as { uni: unknown }).uni = {
    request: vi.fn(),
    getStorageSync: vi.fn((key: string) => storage[key]),
    setStorageSync: vi.fn((key: string, value: unknown) => {
      storage[key] = value
    }),
    removeStorageSync: vi.fn((key: string) => {
      delete storage[key]
    }),
    reLaunch: reLaunchMock,
    showToast: showToastMock,
  }
  tokenStore.clear()
  useUserStore().clear()
  wxEntry.visible = false
})

describe('requireLogin', () => {
  it('有 token 时返回 true 不跳转', () => {
    storage[TOKEN_KEY] = 'def-token'
    expect(requireLogin()).toBe(true)
    expect(reLaunchMock).not.toHaveBeenCalled()
  })

  it('无 token 时 reLaunch 登录页并返回 false', () => {
    expect(requireLogin()).toBe(false)
    expect(reLaunchMock).toHaveBeenCalledWith({ url: '/pages/login/index' })
  })

  it('微信用户未绑定学号（needBind）时强制跳绑定页并返回 false', () => {
    storage[TOKEN_KEY] = 'def-token'
    useUserStore().setNeedBind(true)
    expect(requireLogin()).toBe(false)
    expect(reLaunchMock).toHaveBeenCalledWith({ url: '/pages/wx-login/index' })
  })
})

describe('requireRole', () => {
  it('角色不匹配时提示 40101 并返回 false', () => {
    storage[TOKEN_KEY] = 'def-token'
    useUserStore().setLogin({ id: '1', userRole: 'user' } as never)
    expect(requireRole('admin')).toBe(false)
    expect(showToastMock).toHaveBeenCalledWith({ icon: 'none', title: '无权限' })
  })

  it('角色匹配时返回 true', () => {
    storage[TOKEN_KEY] = 'def-token'
    useUserStore().setLogin({ id: '1', userRole: 'host' } as never)
    expect(requireRole('host')).toBe(true)
    expect(showToastMock).not.toHaveBeenCalled()
  })

  it('未登录时走 requireLogin 返回 false', () => {
    expect(requireRole('admin')).toBe(false)
    expect(reLaunchMock).toHaveBeenCalledWith({ url: '/pages/login/index' })
  })
})

describe('handleAuthError', () => {
  it('40100 清 token 与 store 并跳登录页', () => {
    storage[TOKEN_KEY] = 'def-token'
    useUserStore().setLogin({ id: '1', userRole: 'admin' } as never)
    handleAuthError(new ApiError(40100, '未登录'))
    expect(storage[TOKEN_KEY]).toBeUndefined()
    expect(useUserStore().state.profile).toBeNull()
    expect(reLaunchMock).toHaveBeenCalledWith({ url: '/pages/login/index' })
  })

  it('40330 隐藏小程序入口并 toast', () => {
    wxEntry.visible = true
    handleAuthError(new ApiError(40330, '小程序登录未开启'))
    expect(wxEntry.visible).toBe(false)
    expect(showToastMock).toHaveBeenCalledWith({ icon: 'none', title: '小程序登录未开启' })
  })

  it('40331 在 wx=true 时跳 wx-login，wx=false 仅 toast', () => {
    handleAuthError(new ApiError(40331, 'code 已使用'), true)
    expect(reLaunchMock).toHaveBeenCalledWith({ url: '/pages/wx-login/index' })
    reLaunchMock.mockClear()
    handleAuthError(new ApiError(40331, 'code 已使用'), false)
    expect(reLaunchMock).not.toHaveBeenCalled()
    expect(showToastMock).toHaveBeenCalled()
  })

  it('40337 与默认业务码仅 toast', () => {
    handleAuthError(new ApiError(40337, '账号已绑定'))
    expect(showToastMock).toHaveBeenLastCalledWith({ icon: 'none', title: '账号已绑定' })
    handleAuthError(new ApiError(40300, '无权限访问该接口'))
    expect(showToastMock).toHaveBeenLastCalledWith({ icon: 'none', title: '无权限访问该接口' })
    expect(reLaunchMock).not.toHaveBeenCalled()
  })

  it('非 ApiError 统一提示请求失败', () => {
    handleAuthError(new Error('boom'))
    expect(showToastMock).toHaveBeenCalledWith({ icon: 'none', title: '请求失败' })
  })
})
