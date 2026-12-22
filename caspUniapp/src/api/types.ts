/** 与后端 BaseResponse 对齐（code=0 成功；HTTP 状态通常仍为 200） */
export interface BaseResponse<T> {
  code: number
  data: T
  message: string
}

/** 业务/网络错误统一载体，message 为后端中文提示 */
export class ApiError extends Error {
  code: number

  constructor(code: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }
}
