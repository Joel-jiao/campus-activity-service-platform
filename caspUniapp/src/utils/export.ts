import type { BinaryResponse } from '@/api/http'

/** xlsx MIME 类型（与后端导出响应一致） */
const XLSX_MIME = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

function pickHeader(header: Record<string, string>, name: string): string {
  const lower = name.toLowerCase()
  for (const key of Object.keys(header || {})) {
    if (key.toLowerCase() === lower) {
      return header[key] ?? ''
    }
  }
  return ''
}

/** 清洗文件名：去除路径分隔符/非法字符与空白，空则回退 fallback */
function sanitizeFileName(raw: string, fallback: string): string {
  const cleaned = raw.replace(/[\\/:*?"<>|]/g, '').replace(/\s+/g, '').trim()
  if (!cleaned || cleaned === '.' || cleaned === '..') {
    return fallback
  }
  return cleaned
}

/**
 * 解析 Content-Disposition 的 ASCII filename="..."，无则用 fallback；
 * 大小写不敏感取 content-disposition 头，并清洗非法文件名字符。
 */
export function resolveExportFileName(header: Record<string, string>, fallback: string): string {
  const safeFallback = sanitizeFileName(fallback, 'export.xlsx')
  const disposition = pickHeader(header, 'content-disposition')
  if (!disposition) {
    return safeFallback
  }
  const quoted = /filename\s*=\s*"([^"]+)"/i.exec(disposition)
  if (quoted && quoted[1]) {
    return sanitizeFileName(quoted[1], safeFallback)
  }
  const plain = /filename\s*=\s*([^;]+)/i.exec(disposition)
  if (plain && plain[1]) {
    return sanitizeFileName(plain[1], safeFallback)
  }
  const star = /filename\*\s*=\s*(?:UTF-8'')?([^;]+)/i.exec(disposition)
  if (star && star[1]) {
    let decoded = star[1].trim().replace(/^"|"$/g, '')
    try {
      decoded = decodeURIComponent(decoded)
    } catch {
      // 保留原值
    }
    return sanitizeFileName(decoded, safeFallback)
  }
  return safeFallback
}

/**
 * 导出文件分端落盘：
 * - H5：Blob + URL.createObjectURL + a.download 触发浏览器下载；
 * - MP-WEIXIN：写入 USER_DATA_PATH 后 wx.openDocument 打开（真机项见 F6）。
 * 返回展示用文件名/落盘路径。
 */
export function saveExportFile(res: BinaryResponse, fallback: string): Promise<string> {
  const filename = resolveExportFileName(res.header || {}, fallback)

  // #ifdef H5
  const blob = new Blob([res.data], { type: XLSX_MIME })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  // 延迟释放 Blob URL，避免无头/部分浏览器在下载启动前被撤销
  setTimeout(() => URL.revokeObjectURL(url), 1500)
  return Promise.resolve(filename)
  // #endif

  // #ifdef MP-WEIXIN
  return new Promise<string>((resolve, reject) => {
    try {
      const fs = wx.getFileSystemManager()
      const filePath = `${wx.env.USER_DATA_PATH}/${filename}`
      fs.writeFileSync(filePath, res.data)
      wx.openDocument({
        filePath,
        fileType: 'xlsx',
        showMenu: true,
        success: () => resolve(filePath),
        fail: (err) => {
          const msg = (err as { errMsg?: string } | undefined)?.errMsg || '未知错误'
          reject(new Error(`文件已保存（${filePath}），打开失败：${msg}`))
        },
      })
    } catch (err) {
      reject(err instanceof Error ? err : new Error('导出文件保存失败'))
    }
  })
  // #endif
}
