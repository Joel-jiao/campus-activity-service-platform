import type {
  WxMiniBindRequest,
  WxMiniBindVO,
  WxMiniLoginRequest,
  WxMiniLoginVO,
  WxMiniPhoneRequest,
  WxMiniPhoneVO,
  WxMiniSessionVO,
} from '@/api/generated'
import { get, post } from '@/api/http'

/** 小程序账号绑定（POST /api/wx/mini/bind） */
export function bind(body: WxMiniBindRequest): Promise<WxMiniBindVO> {
  return post<WxMiniBindVO>('/wx/mini/bind', body as unknown as Record<string, unknown>)
}

/** 小程序登录（POST /api/wx/mini/login） */
export function login(body: WxMiniLoginRequest): Promise<WxMiniLoginVO> {
  return post<WxMiniLoginVO>('/wx/mini/login', body as unknown as Record<string, unknown>)
}

/** 小程序退出登录（POST /api/wx/mini/logout） */
export function logout(): Promise<boolean> {
  return post<boolean>('/wx/mini/logout')
}

/** 小程序手机号授权（POST /api/wx/mini/phone） */
export function phone(body: WxMiniPhoneRequest): Promise<WxMiniPhoneVO> {
  return post<WxMiniPhoneVO>('/wx/mini/phone', body as unknown as Record<string, unknown>)
}

/** 小程序会话状态（GET /api/wx/mini/session） */
export function session(): Promise<WxMiniSessionVO> {
  return get<WxMiniSessionVO>('/wx/mini/session')
}
