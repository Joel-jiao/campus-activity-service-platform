/// <reference types="vite/client" />
/// <reference types="@dcloudio/types" />

interface ImportMetaEnv {
  /** H5 端 baseURL（编译期静态替换） */
  readonly VITE_API_BASE_URL_H5: string
  /** 微信小程序端 baseURL（编译期静态替换） */
  readonly VITE_API_BASE_URL_MP: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<Record<string, never>, Record<string, never>, unknown>
  export default component
}

/**
 * 微信小程序全局 wx 最小声明（仅 utils/export.ts 的 #ifdef MP-WEIXIN 分支使用，
 * @dcloudio/types 未在 vue-tsc 下提供该全局；DV-F4 登记）。
 */
declare const wx: {
  env: { USER_DATA_PATH: string }
  getFileSystemManager: () => {
    writeFileSync: (filePath: string, data: ArrayBuffer | string, encoding?: string) => void
  }
  openDocument: (options: {
    filePath: string
    fileType?: string
    showMenu?: boolean
    success?: () => void
    fail?: (err: { errMsg?: string }) => void
  }) => void
}
