import { BASE_URL } from './base-url'
import { tokenStore } from './token'
import { ApiError, type BaseResponse } from './types'

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'DELETE'

export interface RequestOptions {
  /** 业务路径，不含 /api 前缀，例如 '/activityCategory/list' */
  url: string
  method?: HttpMethod
  /** GET 作为 query，POST 作为 JSON body */
  data?: Record<string, unknown>
  header?: Record<string, string>
  /** 二进制响应预留（导出/上传在 F3/F4 实现，F0 不使用） */
  responseType?: 'text' | 'arraybuffer'
}

/**
 * 双端统一请求出口：拼接 baseURL、注入 X-Login-Token、解包 BaseResponse。
 * 成功判定以 code === 0 为准；失败抛 ApiError；40100 先清 token 再抛。
 */
export function request<T>(options: RequestOptions): Promise<T> {
  const { url, method = 'GET', data, header = {}, responseType = 'text' } = options
  const token = tokenStore.get()

  return new Promise<T>((resolve, reject) => {
    uni.request({
      url: BASE_URL + url,
      method,
      data,
      responseType,
      header: {
        'Content-Type': 'application/json',
        ...(token ? { 'X-Login-Token': token } : {}),
        ...header,
      },
      success: (res) => {
        const body = res.data as unknown as Partial<BaseResponse<T>> | undefined
        // 角色权限中间件返回 HTTP 403/401 + 业务信封（code=40300/40100），仍按业务码解析
        const acceptedStatus = res.statusCode === 200 || res.statusCode === 401 || res.statusCode === 403
        if (!acceptedStatus || !body || typeof body.code !== 'number') {
          reject(new ApiError(-1, `网络或响应异常（HTTP ${res.statusCode}）`))
          return
        }
        if (body.code === 0) {
          resolve(body.data as T)
          return
        }
        if (body.code === 40100) {
          tokenStore.clear()
        }
        reject(new ApiError(body.code, body.message ?? '请求失败'))
      },
      fail: (err) => {
        reject(new ApiError(-1, err.errMsg || '请求失败'))
      },
    })
  })
}

export function get<T>(url: string, data?: Record<string, unknown>): Promise<T> {
  return request<T>({ url, method: 'GET', data })
}

export function post<T>(url: string, data?: Record<string, unknown>): Promise<T> {
  return request<T>({ url, method: 'POST', data })
}

/** 二进制响应（导出等）：data 为原始 ArrayBuffer，header 为响应头 */
export interface BinaryResponse {
  data: ArrayBuffer
  header: Record<string, string>
}

function pickHeader(header: Record<string, string>, name: string): string {
  const lower = name.toLowerCase()
  for (const key of Object.keys(header)) {
    if (key.toLowerCase() === lower) {
      return header[key] ?? ''
    }
  }
  return ''
}

function decodeArrayBuffer(buffer: ArrayBuffer): string {
  if (typeof TextDecoder !== 'undefined') {
    return new TextDecoder('utf-8').decode(buffer)
  }
  const bytes = new Uint8Array(buffer)
  let binary = ''
  for (let i = 0; i < bytes.length; i += 1) {
    binary += String.fromCharCode(bytes[i])
  }
  return decodeURIComponent(escape(binary))
}

/**
 * 二进制原始请求（导出专用）：responseType=arraybuffer，返回 { data, header } 供业务层分端落盘。
 * 先判 Content-Type：JSON/文本响应按错误信封解析并抛 ApiError；分端落盘实现留 F4。
 */
export function requestBinary(
  url: string,
  method: HttpMethod,
  data?: Record<string, unknown>,
): Promise<BinaryResponse> {
  const token = tokenStore.get()

  return new Promise<BinaryResponse>((resolve, reject) => {
    uni.request({
      url: BASE_URL + url,
      method,
      data,
      responseType: 'arraybuffer',
      header: {
        'Content-Type': 'application/json',
        ...(token ? { 'X-Login-Token': token } : {}),
      },
      success: (res) => {
        const header = (res.header || {}) as Record<string, string>
        const contentType = pickHeader(header, 'content-type').toLowerCase()
        if (contentType.includes('json') || contentType.startsWith('text/')) {
          let body: Partial<BaseResponse<unknown>> | undefined
          try {
            body = JSON.parse(decodeArrayBuffer(res.data as ArrayBuffer)) as Partial<BaseResponse<unknown>>
          } catch {
            body = undefined
          }
          if (body && typeof body.code === 'number') {
            if (body.code === 40100) {
              tokenStore.clear()
            }
            reject(new ApiError(body.code, body.message ?? '导出失败'))
            return
          }
          reject(new ApiError(-1, `导出失败（响应非二进制，HTTP ${res.statusCode}）`))
          return
        }
        if (res.statusCode !== 200) {
          reject(new ApiError(-1, `导出失败（HTTP ${res.statusCode}）`))
          return
        }
        resolve({ data: res.data as ArrayBuffer, header })
      },
      fail: (err) => {
        reject(new ApiError(-1, err.errMsg || '导出失败'))
      },
    })
  })
}
