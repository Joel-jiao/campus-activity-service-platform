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
