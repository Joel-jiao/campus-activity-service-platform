import type {
  DeleteRequest,
  LoginUserVO,
  Page_User_,
  Page_UserVO_,
  ResetPasswordRequest,
  User,
  UserAddRequest,
  UserBanRequest,
  UserLoginRequest,
  UserQueryRequest,
  UserRegisterRequest,
  UserUpdateMyRequest,
  UserUpdateRequest,
  UserVO,
} from '@/api/generated'
import { get, post } from '@/api/http'

/** 新增用户（POST /api/user/add） */
export function addUser(body: UserAddRequest): Promise<string> {
  return post<string>('/user/add', body as unknown as Record<string, unknown>)
}

/** 封禁/解封用户（POST /api/user/ban） */
export function banUser(body: UserBanRequest): Promise<boolean> {
  return post<boolean>('/user/ban', body as unknown as Record<string, unknown>)
}

/** 逻辑删除用户（POST /api/user/delete） */
export function deleteUser(body: DeleteRequest): Promise<boolean> {
  return post<boolean>('/user/delete', body as unknown as Record<string, unknown>)
}

/** 按 id 取用户实体（GET /api/user/get） */
export function getUserById(id?: string): Promise<User> {
  return get<User>('/user/get', id === undefined ? undefined : { id })
}

/** 取当前登录用户（GET /api/user/get/login） */
export function getLoginUser(): Promise<LoginUserVO> {
  return get<LoginUserVO>('/user/get/login')
}

/** 按 id 取用户脱敏视图（GET /api/user/get/vo） */
export function getUserVOById(id?: string): Promise<UserVO> {
  return get<UserVO>('/user/get/vo', id === undefined ? undefined : { id })
}

/** 用户实体分页（POST /api/user/list/page） */
export function listUserByPage(body: UserQueryRequest): Promise<Page_User_> {
  return post<Page_User_>('/user/list/page', body as unknown as Record<string, unknown>)
}

/** 用户脱敏视图分页（POST /api/user/list/page/vo） */
export function listUserVOByPage(body: UserQueryRequest): Promise<Page_UserVO_> {
  return post<Page_UserVO_>('/user/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 账号密码登录（POST /api/user/login） */
export function userLogin(body: UserLoginRequest): Promise<LoginUserVO> {
  return post<LoginUserVO>('/user/login', body as unknown as Record<string, unknown>)
}

/** 退出登录（POST /api/user/logout） */
export function userLogout(): Promise<boolean> {
  return post<boolean>('/user/logout')
}

/** 注册账号（POST /api/user/register） */
export function userRegister(body: UserRegisterRequest): Promise<string> {
  return post<string>('/user/register', body as unknown as Record<string, unknown>)
}

/** 重置密码（POST /api/user/reset/password） */
export function resetPassword(body: ResetPasswordRequest): Promise<boolean> {
  return post<boolean>('/user/reset/password', body as unknown as Record<string, unknown>)
}

/** 管理员更新用户（POST /api/user/update） */
export function updateUser(body: UserUpdateRequest): Promise<boolean> {
  return post<boolean>('/user/update', body as unknown as Record<string, unknown>)
}

/** 更新我的资料（POST /api/user/update/my） */
export function updateMyUser(body: UserUpdateMyRequest): Promise<boolean> {
  return post<boolean>('/user/update/my', body as unknown as Record<string, unknown>)
}
