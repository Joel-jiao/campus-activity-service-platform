import { beforeEach, describe, expect, it, vi } from 'vitest'
import { get, post, request } from '@/api/http'
import { ApiError } from '@/api/types'

interface UniRequestOptions {
  url: string
  method?: string
  data?: unknown
  responseType?: string
  header?: Record<string, string>
  success?: (res: { statusCode: number; data: unknown; header?: Record<string, string> }) => void
  fail?: (err: { errMsg?: string }) => void
}

const TOKEN_KEY = 'casp_login_token'

let storage: Record<string, unknown>
let requestMock: ReturnType<typeof vi.fn>
let removeStorageMock: ReturnType<typeof vi.fn>

function lastOptions(): UniRequestOptions {
  return requestMock.mock.calls[0][0] as UniRequestOptions
}

function respond(statusCode: number, data: unknown): void {
  lastOptions().success?.({ statusCode, data, header: {} })
}

beforeEach(() => {
  storage = {}
  requestMock = vi.fn()
  removeStorageMock = vi.fn((key: string) => {
    delete storage[key]
  })
  ;(globalThis as unknown as { uni: unknown }).uni = {
    request: requestMock,
    getStorageSync: vi.fn((key: string) => storage[key]),
    setStorageSync: vi.fn((key: string, value: unknown) => {
      storage[key] = value
    }),
    removeStorageSync: removeStorageMock,
  }
})

describe('http request', () => {
  it('code=0 时解包 data', async () => {
    const promise = request<{ id: number }>({ url: '/activity/get/vo', method: 'GET', data: { id: 1 } })
    expect(requestMock).toHaveBeenCalledTimes(1)
    const options = lastOptions()
    expect(options.url.endsWith('/activity/get/vo')).toBe(true)
    expect(options.method).toBe('GET')
    respond(200, { code: 0, data: { id: 1 }, message: 'ok' })
    await expect(promise).resolves.toEqual({ id: 1 })
  })

  it('业务码非 0 时抛 ApiError', async () => {
    const promise = request({ url: '/user/update', method: 'POST', data: {} })
    respond(200, { code: 40000, message: '请求参数错误', data: null })
    await expect(promise).rejects.toMatchObject({ name: 'ApiError', code: 40000, message: '请求参数错误' })
  })

  it('HTTP 403 且响应体含业务码时按业务码解析', async () => {
    const promise = request({ url: '/activity/add', method: 'POST', data: {} })
    respond(403, { code: 40300, message: '无权限访问该接口', data: null })
    await expect(promise).rejects.toMatchObject({ code: 40300, message: '无权限访问该接口' })
  })

  it('HTTP 401 + 40100 时清除 token 并抛 40100', async () => {
    storage[TOKEN_KEY] = 'def-token'
    const promise = request({ url: '/user/get/login', method: 'GET' })
    respond(401, { code: 40100, message: '未登录', data: null })
    await expect(promise).rejects.toMatchObject({ code: 40100, message: '未登录' })
    expect(removeStorageMock).toHaveBeenCalledWith(TOKEN_KEY)
    expect(storage[TOKEN_KEY]).toBeUndefined()
  })

  it('HTTP 500 时抛 -1 网络或响应异常', async () => {
    const promise = request({ url: '/activity/list/page/vo', method: 'POST', data: {} })
    respond(500, { code: 0, data: null, message: 'ok' })
    await expect(promise).rejects.toMatchObject({ code: -1 })
  })

  it('响应体非业务信封时抛 -1', async () => {
    const promise = request({ url: '/activityCategory/list', method: 'GET' })
    respond(200, 'not-json')
    await expect(promise).rejects.toMatchObject({ code: -1 })
  })

  it('fail 回调抛 -1 并携带 errMsg', async () => {
    const promise = request({ url: '/activityCategory/list', method: 'GET' })
    lastOptions().fail?.({ errMsg: 'request:fail timeout' })
    await expect(promise).rejects.toMatchObject({ code: -1, message: 'request:fail timeout' })
  })

  it('存在 token 时注入 X-Login-Token，缺失时不注入', async () => {
    request({ url: '/user/get/login', method: 'GET' }).catch(() => undefined)
    expect(lastOptions().header?.['X-Login-Token']).toBeUndefined()

    storage[TOKEN_KEY] = 'def-token'
    requestMock.mockClear()
    request({ url: '/user/get/login', method: 'GET' }).catch(() => undefined)
    expect(lastOptions().header?.['X-Login-Token']).toBe('def-token')
  })

  it('post 透传 POST 方法与请求体', async () => {
    const promise = post<boolean>('/user/logout', { reason: 'def' })
    const options = lastOptions()
    expect(options.method).toBe('POST')
    expect(options.data).toEqual({ reason: 'def' })
    respond(200, { code: 0, data: true, message: 'ok' })
    await expect(promise).resolves.toBe(true)
  })

  it('get 透传 GET 方法与查询参数', async () => {
    const promise = get<unknown>('/user/get/vo', { id: '1' })
    const options = lastOptions()
    expect(options.method).toBe('GET')
    expect(options.data).toEqual({ id: '1' })
    respond(200, { code: 0, data: { id: '1' }, message: 'ok' })
    await expect(promise).resolves.toEqual({ id: '1' })
  })

  it('ApiError 保留业务 message 兜底', async () => {
    const promise = request({ url: '/user/login', method: 'POST', data: {} })
    respond(200, { code: 50000 })
    try {
      await promise
      throw new Error('should not resolve')
    } catch (err) {
      expect(err).toBeInstanceOf(ApiError)
      expect((err as ApiError).code).toBe(50000)
      expect((err as ApiError).message).toBe('请求失败')
    }
  })
})
