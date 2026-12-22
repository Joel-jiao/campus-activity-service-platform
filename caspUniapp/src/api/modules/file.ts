import { BASE_URL } from '@/api/base-url'
import { tokenStore } from '@/api/token'
import { ApiError, type BaseResponse } from '@/api/types'

/**
 * 文件上传（POST /api/file/upload，multipart/form-data）。
 * 独立于 http.ts：uni.uploadFile 走 multipart，biz 随表单字段一起提交；成功解包 data，失败抛 ApiError。
 */
export function uploadFile(filePath: string, biz?: string): Promise<string> {
  const token = tokenStore.get()

  return new Promise<string>((resolve, reject) => {
    uni.uploadFile({
      url: BASE_URL + '/file/upload',
      filePath,
      name: 'file',
      formData: biz === undefined ? {} : { biz },
      header: token ? { 'X-Login-Token': token } : {},
      success: (res) => {
        let body: Partial<BaseResponse<string>> | undefined
        try {
          body = JSON.parse(res.data) as Partial<BaseResponse<string>>
        } catch {
          body = undefined
        }
        if (res.statusCode !== 200 || !body || typeof body.code !== 'number') {
          reject(new ApiError(-1, `上传失败（HTTP ${res.statusCode}）`))
          return
        }
        if (body.code === 0) {
          resolve(body.data as string)
          return
        }
        if (body.code === 40100) {
          tokenStore.clear()
        }
        reject(new ApiError(body.code, body.message ?? '上传失败'))
      },
      fail: (err) => {
        reject(new ApiError(-1, err.errMsg || '上传失败'))
      },
    })
  })
}
