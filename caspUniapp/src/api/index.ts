/**
 * 接口层统一出口：12 个业务模块（65 个业务端点）+ 生成模型类型 + 传输信封/错误类型。
 * 运行时请求统一走 ./http；上传走 modules/file 的 uni.uploadFile 封装。
 */
export * from './modules/activity'
export * from './modules/activityCategory'
export * from './modules/checkIn'
export * from './modules/credit'
export * from './modules/dashboard'
export * from './modules/feedback'
export * from './modules/file'
export * from './modules/notification'
export * from './modules/operationLog'
export * from './modules/signUp'
export * from './modules/user'
export * from './modules/wx'

export * from './generated'
export { ApiError } from './types'
export type { BaseResponse } from './types'
export type { BinaryResponse } from './http'
